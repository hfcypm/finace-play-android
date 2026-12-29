# Generated route-table roots are instantiated reflectively (constructor) and their
# loadInto(...) registrations are invoked through the IRouteRoot interface. Keeping
# only the constructor lets R8 strip loadInto in full mode, which silently empties
# Warehouse.groupsIndex and makes every navigation fail with NoRouteFoundException.
# The generated classes are tiny -- keep everything (names included).
-keep,allowoptimization class io.navcore.router.routes.** {
    public <init>();
    *;
}

# AutowiredServiceImpl resolves each generated injector from the target class name at runtime.
# Keep the names of classes that declare injected fields so R8 cannot break that relationship.
-keep,allowoptimization,allowshrinking class * {
    @io.navcore.router.facade.annotation.Autowired <fields>;
}

# Generated injectors are loaded only through Class.forName(targetName + suffix).
-keep,allowoptimization class * implements io.navcore.router.facade.template.ISyringe {
    public <init>();
    public void inject(java.lang.Object);
}

# Route metadata stores providers and interceptors as Class values, then creates them through
# public no-argument constructors at runtime. Their class names may still be obfuscated.
-keepclassmembers,allowoptimization,allowobfuscation class * implements io.navcore.router.facade.template.IProvider {
    public <init>();
}
-keepclassmembers,allowoptimization,allowobfuscation class * implements io.navcore.router.facade.template.IInterceptor {
    public <init>();
}

# Fragment routes use the same reflective public no-argument constructor contract.
# Older AndroidX releases do not supply their own Fragment constructor rules.
-keepclassmembers,allowoptimization,allowobfuscation class * extends androidx.fragment.app.Fragment {
    public <init>();
}
-keepclassmembers,allowoptimization,allowobfuscation class * extends android.app.Fragment {
    public <init>();
}

# by-type provider lookup uses the interface's canonical name as the generated map key.
-keep,allowoptimization interface * implements io.navcore.router.facade.template.IProvider
