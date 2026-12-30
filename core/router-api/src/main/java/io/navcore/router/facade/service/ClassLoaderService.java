/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.facade.service;

import io.navcore.router.facade.template.IProvider;

/**
 * Get class by user, maybe someone use InstantRun and other tech will move dex files.
 *
 * @author zhilong <a href="mailto:zhilong.lzl@alibaba-inc.com">Contact me.</a>
 * @version 1.0
 * @since 2017/2/23 下午12:16
 
 *
 * NavCore 运行时边界：这是路由运行时用于获取生成类/服务实现的扩展点。具体 ClassLoader 策略由宿主或运行时 Provider 提供，保持对 Instant Run、分包或自定义加载环境的适配能力。
 */
public interface ClassLoaderService extends IProvider {
    /** 返回路由运行时需要加载的目标类；具体加载策略由服务实现负责。 */
    Class<?> forName();
}
