package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 资讯文章（id 对应 encodedSeq）页的页面级参数模型（宿主层，见 core/ROUTER.md §10）：站内导航的类型安全快照。
 * 序列化布局：version -> id, url, title（只增尾部字段，演进时递增 VERSION）。
 
 *
 * Finance 产品 UI 与导航层：该类型属于当前 Finance 应用的页面承载、参数传递、导航适配或兼容展示组件。Activity/导航与生命周期由宿主集成，页面参数对象应保持轻量且只表达页面输入；通用可复用图表/列表能力优先沉淀在 core:uikit。该模块依赖 Finance 产品 UI 语义，不等同于宿主无关的基础 UI Framework。
 */
public final class ArticleParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String id;
    public final String url;
    public final String title;
    private ArticleParam(int version, String id, String url, String title) {
        this.version = version;
        this.id = id != null ? id : "";
        this.url = url != null ? url : "";
        this.title = title != null ? title : "";
    }

    public ArticleParam(String id, String url, String title) {
        this(VERSION, id, url, title);
    }

    private ArticleParam(Parcel in) {
        int v = in.readInt();
        this.version = v;
        this.id = in.readString();
        this.url = in.readString();
        this.title = in.readString();
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(version);
        dest.writeString(id);
        dest.writeString(url);
        dest.writeString(title);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Parcelable.Creator<ArticleParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public ArticleParam createFromParcel(Parcel in) {
            return new ArticleParam(in);
        }

        @Override
        public ArticleParam[] newArray(int size) {
            return new ArticleParam[size];
        }
    };
}
