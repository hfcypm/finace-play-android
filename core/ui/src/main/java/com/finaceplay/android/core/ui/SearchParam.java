package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 搜索页（query 为预填查询词，可空）页的页面级参数模型（宿主层，见 core/ROUTER.md §10）：站内导航的类型安全快照。
 * 序列化布局：version -> query（只增尾部字段，演进时递增 VERSION）。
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
