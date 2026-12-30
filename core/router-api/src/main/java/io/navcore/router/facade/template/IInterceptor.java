/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.facade.template;

import io.navcore.router.facade.Postcard;
import io.navcore.router.facade.callback.InterceptorCallback;

/**
 * Used for inject custom logic when navigation.
 *
 * @author Alex <a href="mailto:zhilong.liu@aliyun.com">Contact me.</a>
 * @version 1.0
 * @since 16/8/23 13:56
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
public interface IInterceptor extends IProvider {

    /**
     * The operation of this interceptor.
     * <p>
     * Implementations must invoke exactly one method on {@code callback}. The
     * callback may be invoked asynchronously, but navigation is interrupted if
     * the entire interceptor chain does not finish before the postcard timeout.
     * Calls made after the first callback or after the timeout are ignored.
     *
     * @param postcard meta
     * @param callback cb
     */
    void process(Postcard postcard, InterceptorCallback callback);
}
