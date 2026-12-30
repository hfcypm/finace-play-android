package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 主页面/列表页的通用入口参数（宿主层）：无业务载荷时全站统一用它承载「从哪来」，
 * 使所有导航都符合页面级参数契约，后续可扩展 tab/筛选预设/埋点来源而不改导航签名。
 * 列表页当前忽略其内容（接受即契约）；深链/旧入口不带参数时页面照常工作。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class EntryParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String source;
    public final int tab;

    public EntryParam(String source, int tab) {
        this(VERSION, source, tab);
    }

    private EntryParam(int version, String source, int tab) {
        this.version = version;
        this.source = source != null ? source : "";
        this.tab = tab;
    }

    private EntryParam(Parcel in) {
        int v = in.readInt();
        this.version = v;
        this.source = in.readString();
        this.tab = in.readInt();
    }

    public static EntryParam of(String source) {
        return new EntryParam(source, 0);
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(version);
        dest.writeString(source);
        dest.writeInt(tab);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Parcelable.Creator<EntryParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public EntryParam createFromParcel(Parcel in) {
            return new EntryParam(in);
        }

        @Override
        public EntryParam[] newArray(int size) {
            return new EntryParam[size];
        }
    };
}
