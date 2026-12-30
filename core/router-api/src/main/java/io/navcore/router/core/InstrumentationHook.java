/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router.core;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import io.navcore.router.launcher.NavCore;
import io.navcore.router.utils.Consts;
import io.navcore.router.utils.TextUtils;

import java.lang.reflect.Field;


/**
 * Use NavCore.getInstance().inject(this) now!
 *
 * Hook the instrumentation, inject values for activity's field.
 * Support normal activity only, not contain unit test.
 *
 * @author Alex <a href="mailto:zhilong.liu@aliyun.com">Contact me.</a>
 * @version 1.0
 * @since 2016/11/24 16:42
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
@Deprecated
public class InstrumentationHook extends Instrumentation {
    /**
     * Hook the instrumentation's newActivity, inject
     * <p>
     * Perform instantiation of the process's {@link Activity} object.  The
     * default implementation provides the normal system behavior.
     *
     * @param cl        The ClassLoader with which to instantiate the object.
     * @param className The name of the class implementing the Activity
     *                  object.
     * @param intent    The Intent object that specified the activity class being
     *                  instantiated.
     * @return The newly instantiated Activity object.
     */
    public Activity newActivity(ClassLoader cl, String className,
                                Intent intent)
            throws InstantiationException, IllegalAccessException,
            ClassNotFoundException {

//        return (Activity)cl.loadClass(className).newInstance();

        Class<?> targetActivity = cl.loadClass(className);
        Object instanceOfTarget = targetActivity.newInstance();

        if (NavCore.canAutoInject()) {
            try {
                String[] autoInjectParams = intent.getStringArrayExtra(NavCore.AUTO_INJECT);
                if (null != autoInjectParams && autoInjectParams.length > 0) {
                    Bundle extras = intent.getExtras();
                    for (String paramsName : autoInjectParams) {
                        String fieldName = TextUtils.getLeft(paramsName);
                        Object value = null == extras ? null : extras.get(fieldName);
                        if (null != value) {
                            try {
                                Field injectField = targetActivity.getDeclaredField(fieldName);
                                injectField.setAccessible(true);
                                injectField.set(instanceOfTarget, value);
                            } catch (Exception e) {
                                logError("Inject values for activity error! [" + e.getMessage() + "]");
                            }
                        }
                    }
                }
            } catch (RuntimeException malformedExtras) {
                // Activity creation must not be aborted by malformed or unparcelable Intent extras.
                logWarning("Skip legacy auto-inject for malformed activity extras. ["
                        + malformedExtras.getClass().getSimpleName() + "]");
            }
        }

        return (Activity) instanceOfTarget;
    }

    private static void logError(String message) {
        if (NavCore.logger == null) {
            Log.e(Consts.TAG, message);
        } else {
            NavCore.logger.error(Consts.TAG, message);
        }
    }

    private static void logWarning(String message) {
        if (NavCore.logger == null) {
            Log.w(Consts.TAG, message);
        } else {
            NavCore.logger.warning(Consts.TAG, message);
        }
    }
}
