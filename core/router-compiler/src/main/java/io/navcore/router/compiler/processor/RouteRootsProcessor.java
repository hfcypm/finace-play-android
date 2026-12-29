package io.navcore.router.compiler.processor;

import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.ClassLoader;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.annotation.processing.TypeElement;
import javax.lang.model.SourceVersion;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;

/**
 * Build-time route-root aggregator (host opt-in, no-op unless configured).
 *
 * Instead of the host application hand-listing every generated
 * {@code NavCore$$Root$$<module>} class, this processor scans the compile
 * classpath for class files in {@code io.navcore.router.routes} named
 * {@code NavCore$$Root$$*} and generates a holder class with a
 * {@code Class<?>[] ALL} array the composition root passes to the router
 * bootstrap. Adding a feature module then needs no registration edit:
 * its generated root appears on the classpath and is picked up next build.
 *
 * This is deliberately a build-time file scan, not a runtime dex scan:
 * runtime scanning costs cold-start time, breaks under Robolectric, and is
 * at the mercy of splits/R8. The generated references are ordinary class
 * literals — type-safe, keep-rule friendly, zero runtime cost.
 *
 * Enable (app/host module only) via:
 * <pre>
 *     annotationProcessor project(':core:router-compiler')
 *     tasks.withType(JavaCompile).configureEach {
 *         options.compilerArgs += [
 *             '-processor', 'io.navcore.router.compiler.processor.RouteRootsProcessor',
 *             '-ANAVCORE_ROOTS_HOLDER=com.example.AppRouteRoots']
 *     }
 * </pre>
 * The explicit {@code -processor} keeps RouteProcessor (which requires a
 * module-name option) out of the host module. The framework's own root
 * ({@code NavCore$$Root$$navcoreapi}) is excluded here; the bootstrap
 * registers it first. Without the option this processor does nothing, so
 * it is safe to leave registered in META-INF/services for all modules.
 */
@SupportedAnnotationTypes("*")
@SupportedSourceVersion(SourceVersion.latestSupported())
public class RouteRootsProcessor extends AbstractProcessor {
    private static final String OPTION_HOLDER = "NAVCORE_ROOTS_HOLDER";
    private static final String ROUTES_PACKAGE_PATH = "io/navcore/router/routes";
    private static final String ROUTES_PACKAGE = "io.navcore.router.routes";
    private static final String ROOT_PREFIX = "NavCore$$Root$$";
    private static final String FRAMEWORK_ROOT = ROUTES_PACKAGE + "." + ROOT_PREFIX + "navcoreapi";

    private Messager messager;
    private Filer filer;
    private String holderClass;
    private boolean generated;

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        messager = processingEnv.getMessager();
        filer = processingEnv.getFiler();
        String option = processingEnv.getOptions().get(OPTION_HOLDER);
        holderClass = option == null || option.trim().isEmpty() ? null : option.trim();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (holderClass == null || generated) {
            return false;
        }
        generated = true;
        Set<String> roots = scanRouteRoots();
        if (roots.isEmpty()) {
            messager.printMessage(Diagnostic.Kind.WARNING,
                    "RouteRootsProcessor: NAVCORE_ROOTS_HOLDER=" + holderClass
                            + " but no " + ROOT_PREFIX + "* class files found under "
                            + ROUTES_PACKAGE + " on the compile classpath; "
                            + "generated holder will be empty and navigation will not resolve.");
        }
        generate(roots);
        return false;
    }

    /** Enumerate generated root classes on the compile classpath (dirs and jars). */
    private Set<String> scanRouteRoots() {
        Set<String> roots = new TreeSet<>();
        Set<URL> seen = new LinkedHashSet<>();
        for (ClassLoader loader : candidateLoaders()) {
            if (loader == null) {
                continue;
            }
            try {
                Enumeration<URL> urls = loader.getResources(ROUTES_PACKAGE_PATH);
                while (urls.hasMoreElements()) {
                    URL url = urls.nextElement();
                    if (seen.add(url)) {
                        scanUrl(url, roots);
                    }
                }
            } catch (IOException ignored) {
                // Enumeration is best-effort across loaders; empty result warns.
            }
        }
        roots.remove(FRAMEWORK_ROOT);
        return roots;
    }

    private List<ClassLoader> candidateLoaders() {
        List<ClassLoader> loaders = new ArrayList<>(3);
        ClassLoader own = getClass().getClassLoader();
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        ClassLoader system = ClassLoader.getSystemClassLoader();
        if (own != null) loaders.add(own);
        if (context != null && context != own) loaders.add(context);
        if (system != null && system != own && system != context) loaders.add(system);
        return loaders;
    }

    private void scanUrl(URL url, Set<String> roots) {
        String protocol = url.getProtocol();
        if ("file".equals(protocol)) {
            File dir;
            try {
                dir = new File(url.toURI());
            } catch (Exception ignored) {
                return;
            }
            if (!dir.isDirectory()) {
                return;
            }
            try (Stream<java.nio.file.Path> entries = Files.list(dir.toPath())) {
                entries.forEach(path -> {
                    String name = path.getFileName().toString();
                    if (name.endsWith(".class")) {
                        addCandidate(name.substring(0, name.length() - ".class".length()), roots);
                    }
                });
            } catch (IOException ignored) {
                // Unreadable root: skip (empty result warns at the end).
            }
        } else if ("jar".equals(protocol)) {
            JarFile jar = null;
            try {
                JarURLConnection connection = (JarURLConnection) url.openConnection();
                connection.setUseCaches(false);
                jar = connection.getJarFile();
                Enumeration<JarEntry> entries = jar.entries();
                String prefix = ROUTES_PACKAGE_PATH + "/";
                while (entries.hasMoreElements()) {
                    String entry = entries.nextElement().getName();
                    if (entry.startsWith(prefix) && entry.endsWith(".class")) {
                        String simple = entry.substring(prefix.length(),
                                entry.length() - ".class".length());
                        if (simple.indexOf('/') < 0) {
                            addCandidate(simple, roots);
                        }
                    }
                }
            } catch (IOException ignored) {
                // Skip unreadable jar.
            } finally {
                if (jar != null) {
                    try {
                        jar.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }
        // Other protocols (bundle:, jrt:) are ignored.
    }

    private void addCandidate(String simpleName, Set<String> roots) {
        if (simpleName.startsWith(ROOT_PREFIX)
                && simpleName.substring(ROOT_PREFIX.length()).matches("[A-Za-z0-9_]+")) {
            roots.add(ROUTES_PACKAGE + "." + simpleName);
        }
    }

    private void generate(Set<String> roots) {
        int dot = holderClass.lastIndexOf('.');
        if (dot <= 0 || dot == holderClass.length() - 1) {
            messager.printMessage(Diagnostic.Kind.ERROR,
                    "RouteRootsProcessor: NAVCORE_ROOTS_HOLDER must be a fully-qualified class name, was: "
                            + holderClass);
            return;
        }
        String pkg = holderClass.substring(0, dot);
        String simple = holderClass.substring(dot + 1);
        StringBuilder src = new StringBuilder();
        src.append("package ").append(pkg).append(";\n\n");
        src.append("// Generated by RouteRootsProcessor: build-time classpath scan of ")
                .append(ROUTES_PACKAGE).append(" for ").append(ROOT_PREFIX)
                .append("* class files. Do not edit by hand — add/remove modules instead.\n");
        src.append("public final class ").append(simple).append(" {\n");
        src.append("    private ").append(simple).append("() { }\n\n");
        src.append("    /** Feature module route roots found on the compile classpath, sorted. ")
                .append("The framework root (navcoreapi) is excluded; the bootstrap registers it first. */\n");
        src.append("    public static final Class<?>[] ALL = ");
        if (roots.isEmpty()) {
            src.append("new Class<?>[0];\n");
        } else {
            src.append("{\n");
            for (String root : roots) {
                src.append("        ").append(root).append(".class,\n");
            }
            src.append("    };\n");
        }
        src.append("}\n");
        try {
            JavaFileObject file = filer.createSourceFile(holderClass);
            try (Writer writer = file.openWriter()) {
                writer.write(src.toString());
            }
        } catch (IOException e) {
            // Incremental builds may already hold a generated copy; the
            // previous output is reused. Clean builds always regenerate.
            messager.printMessage(Diagnostic.Kind.WARNING,
                    "RouteRootsProcessor: cannot write " + holderClass + " (" + e
                            + "); keeping any existing generated file.");
        }
    }
}
