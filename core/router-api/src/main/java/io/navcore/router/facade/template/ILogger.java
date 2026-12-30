/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.facade.template;

import io.navcore.router.utils.Consts;

/**
 * Logger
 *
 * @author 正纬 <a href="mailto:zhilong.liu@aliyun.com">Contact me.</a>
 * @version 1.0
 * @since 16/5/16 下午5:39
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
public interface ILogger {

    boolean isShowLog = false;
    boolean isShowStackTrace = false;
    String defaultTag = Consts.TAG;

    void showLog(boolean isShowLog);

    void showStackTrace(boolean isShowStackTrace);

    void debug(String tag, String message);

    void info(String tag, String message);

    void warning(String tag, String message);

    void error(String tag, String message);

    void error(String tag, String message, Throwable e);

    void monitor(String message);

    boolean isMonitorMode();

    String getDefaultTag();
}
