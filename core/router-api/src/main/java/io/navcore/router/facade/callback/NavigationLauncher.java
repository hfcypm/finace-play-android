/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.facade.callback;

import android.content.Intent;

/**
 * Delegates the launch of an activity route to a caller-owned launcher.
 *
 * <p>The caller is responsible for registering the launcher, keeping it bound to the correct
 * lifecycle, and receiving the activity result. NavCore invokes this callback on the main thread
 * after route completion, pretreatment, and interceptors have succeeded.</p>
 *
 * <p>This interface can be used as an adapter for AndroidX
 * {@code ActivityResultLauncher<Intent>} without requiring NavCore itself to depend on AndroidX.</p>
 *
 * <p>The caller also owns Activity Result API launch options. Options configured through
 * {@code Postcard.withOptionsCompat(...)} are consumed only by NavCore's built-in launch path.</p>
 *
 * @author Alex Liu
 * @since 1.6.0
 */
public interface NavigationLauncher {

    /**
     * Launch the completed activity-route intent.
     *
     * @param intent intent containing the resolved destination, extras, action, and flags
     
 *
 * NavCore 运行时边界：这是调用方与路由运行时之间的 Activity 启动适配契约。启动器的注册和生命周期归宿主负责，路由库只在导航流程完成后委托启动，不接管 Activity Result API 的注册责任。
 */
    void launch(Intent intent);
}
