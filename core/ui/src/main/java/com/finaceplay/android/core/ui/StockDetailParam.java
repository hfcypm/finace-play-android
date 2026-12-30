package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 个股详情页的页面级参数模型（宿主层）：导航方把「这一屏需要什么」打包成一个类型安全的快照，
 * 目标页据此装载（code/title 缺失时回退常规 extras，兼容深链入口）。
 *
 * <p>注意三层分离：本类不是 API/领域模型（不进 core:model、不过网络），只是跨页面的展示契约；
 * 字段演进时递增 {@link #VERSION}，读取端按版本分支（当前仅 v1）。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class StockDetailParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String code;
    public final String title;
    public final String assetType;

    public StockDetailParam(String code, String title, String assetType) {
        this(VERSION, code, title, assetType);
    }

    private StockDetailParam(int version, String code, String title, String assetType) {
        this.version = version;
        this.code = code != null ? code : "";
        this.title = title != null ? title : "";
        this.assetType = assetType != null ? assetType : "";
    }

    private StockDetailParam(Parcel in) {
        int v = in.readInt();
        this.version = v;
        // v1 布局：version, code, title, assetType。未来加字段时在此按 v 分支读尾。
        this.code = in.readString();
        this.title = in.readString();
        this.assetType = in.readString();
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(version);
        dest.writeString(code);
        dest.writeString(title);
        dest.writeString(assetType);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Parcelable.Creator<StockDetailParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public StockDetailParam createFromParcel(Parcel in) {
            return new StockDetailParam(in);
        }

        @Override
        public StockDetailParam[] newArray(int size) {
            return new StockDetailParam[size];
        }
    };
}
