/* Modified downstream: package relocation / NavCore adaptation. See core/router-api/NOTICE for upstream attribution and change record. */
package io.navcore.router;

import android.os.Parcelable;

/**
 * 页面级模型参数的通用契约：跨页面传递的「一屏数据快照」实现此接口经 Parcelable 传递，
 * 替代散落的（code, title, ...）字符串参数。
 *
 * <p>实现约定（宿主层模型遵守，框架只认契约）：
 * <ul>
 *   <li>必须提供 {@code public static final Parcelable.Creator<T> CREATOR}；</li>
 *   <li>字段只放可序列化的小数据（标识符、标题、少量枚举/数值），总体积远低于 Binder 上限
 *       （经验值 &lt; 50KB）；不要放回调、长列表、Bitmap 或运行时不可重建的对象；</li>
 *   <li>序列化首位放 {@code int version}，字段演进时按版本分支读取，保证新旧包共存；</li>
 *   <li>参数与领域/API 模型分离：它是「导航瞬间这一屏需要什么」的快照，目标页据此自行装载数据。</li>
 * </ul>
 *
 * <p>写入与读取统一走 {@link PageParams}：导航方 {@code PageParams.write(postcard, param)}，
 * 页面方 {@code PageParams.read(getIntent(), ParamType.class)}（读不到返回 null，页面回退到
 * 常规 extras / 深链参数，见 ROUTER.md §10）。
 
 *
 * NavCore 可选路由运行时：该类型参与导航请求、路由元数据、页面参数、拦截器/Provider 或自动注入的运行时协作。运行时依赖 router-compiler 在编译期生成并由宿主注册的 Root/Group/Syringe 实现；宿主需按初始化约定完成注册后再发起导航。NavCore 是可选方案，不是 Android 宿主必须采用的导航框架。
 */
public interface PageParam extends Parcelable {
}
