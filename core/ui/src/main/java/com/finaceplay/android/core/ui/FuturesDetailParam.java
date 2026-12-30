package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 期货合约详情页的页面级参数模型（宿主层，见 core/ROUTER.md §10）：站内导航的类型安全快照。
 * 序列化布局：version -> code, title（只增尾部字段，演进时递增 VERSION）。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class FuturesDetailParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String code;
    public final String title;
    private FuturesDetailParam(int version, String code, String title) {
        this.version = version;
        this.code = code != null ? code : "";
        this.title = title != null ? title : "";
    }

    public FuturesDetailParam(String code, String title) {
        this(VERSION, code, title);
    }

    private FuturesDetailParam(Parcel in) {
        int v = in.readInt();
        this.version = v;
        this.code = in.readString();
        this.title = in.readString();
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(version);
        dest.writeString(code);
        dest.writeString(title);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Parcelable.Creator<FuturesDetailParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public FuturesDetailParam createFromParcel(Parcel in) {
            return new FuturesDetailParam(in);
        }

        @Override
        public FuturesDetailParam[] newArray(int size) {
            return new FuturesDetailParam[size];
        }
    };
}
