/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.core;

import android.content.Context;

import io.navcore.router.exception.HandlerException;
import io.navcore.router.facade.Postcard;
import io.navcore.router.facade.annotation.Route;
import io.navcore.router.facade.callback.InterceptorCallback;
import io.navcore.router.facade.service.InterceptorService;
import io.navcore.router.facade.template.IInterceptor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static io.navcore.router.launcher.NavCore.logger;
import static io.navcore.router.utils.Consts.TAG;

/**
 * All of interceptors
 *
 * @author zhilong <a href="mailto:zhilong.lzl@alibaba-inc.com">Contact me.</a>
 * @version 1.0
 * @since 2017/2/23 下午2:09
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
@Route(path = "/navcore/service/interceptor")
public class InterceptorServiceImpl implements InterceptorService {
    private static final long INTERCEPTOR_INIT_TIMEOUT_SECONDS = 10;
    private final InterceptorInitState interceptorInitState = new InterceptorInitState();
    private final List<IInterceptor> interceptors = new ArrayList<>();

    @Override
    public void doInterceptions(final Postcard postcard, final InterceptorCallback callback) {
        InterceptorInitState.Result initResult;
        try {
            initResult = interceptorInitState.await(INTERCEPTOR_INIT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            HandlerException interruption = new HandlerException("Interceptor initialization was interrupted.");
            interruption.initCause(ex);
            callback.onInterrupt(interruption);
            return;
        }

        if (initResult.getOutcome() == InterceptorInitState.Outcome.TIMEOUT) {
            callback.onInterrupt(new HandlerException("Interceptors initialization takes too much time."));
            return;
        } else if (initResult.getOutcome() == InterceptorInitState.Outcome.FAILURE) {
            callback.onInterrupt(initResult.getFailure());
            return;
        }

        if (!interceptors.isEmpty()) {
            InterceptorChain interceptorChain = new InterceptorChain(interceptors, postcard, callback);
            try {
                interceptorChain.scheduleTimeout(postcard.getTimeout(), TimeUnit.SECONDS);
                LogisticsCenter.executor.execute(interceptorChain);
            } catch (RuntimeException exception) {
                interceptorChain.interrupt(exception);
            }
        } else {
            callback.onContinue(postcard);
        }
    }

    @Override
    public void init(final Context context) {
        interceptorInitState.start();
        // An old async initializer must not read or modify a later debug re-init's registry.
        final List<Class<? extends IInterceptor>> interceptorClasses =
                new ArrayList<>(Warehouse.interceptorsIndex.values());
        if (interceptorClasses.isEmpty()) {
            interceptorInitState.succeed();
            return;
        }
        try {
            LogisticsCenter.executor.execute(new Runnable() {
                @Override
                public void run() {
                    for (Class<? extends IInterceptor> interceptorClass : interceptorClasses) {
                        try {
                            IInterceptor iInterceptor = interceptorClass.getConstructor().newInstance();
                            iInterceptor.init(context);
                            interceptors.add(iInterceptor);
                        } catch (Exception ex) {
                            HandlerException failure = interceptorInitFailure(interceptorClass, ex);
                            interceptorInitState.fail(failure);
                            logger.error(TAG, failure.getMessage(), ex);
                            return;
                        }
                    }

                    interceptorInitState.succeed();
                    logger.info(TAG, "NavCore interceptors init over.");
                }
            });
        } catch (RuntimeException ex) {
            HandlerException failure = new HandlerException(
                    TAG + "NavCore interceptor init task rejected! reason = ["
                            + LogisticsCenter.describeFailure(ex) + "]",
                    ex
            );
            interceptorInitState.fail(failure);
            throw failure;
        }
    }

    static HandlerException interceptorInitFailure(Class<? extends IInterceptor> interceptorClass, Exception cause) {
        return new HandlerException(
                TAG + "NavCore init interceptor error! name = [" + interceptorClass.getName()
                        + "], reason = [" + LogisticsCenter.describeFailure(cause) + "]",
                cause
        );
    }
}
