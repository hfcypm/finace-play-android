package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 搜索页（query 为预填查询词，可空）页的页面级参数模型（宿主层，见 core/ROUTER.md §10）：站内导航的类型安全快照。
 * 序列化布局：version -> query（只增尾部字段，演进时递增 VERSION）。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class SearchParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String query;
    private SearchParam(int version, String query) {
        this.version = version;
        this.query = query != null ? query : "";
    }

    public SearchParam(String query) {
        this(VERSION, query);
    }

    private SearchParam(Parcel in) {
        int v = in.readInt();
        this.version = v;
        this.query = in.readString();
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(version);
        dest.writeString(query);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Parcelable.Creator<SearchParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public SearchParam createFromParcel(Parcel in) {
            return new SearchParam(in);
        }

        @Override
        public SearchParam[] newArray(int size) {
            return new SearchParam[size];
        }
    };
}
