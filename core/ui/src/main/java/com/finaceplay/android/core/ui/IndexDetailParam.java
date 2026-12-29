package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 指数详情页的页面级参数模型（宿主层，见 core/ROUTER.md §10）：站内导航的类型安全快照。
 * 序列化布局：version -> code, title（只增尾部字段，演进时递增 VERSION）。
 */
public final class IndexDetailParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String code;
    public final String title;
    private IndexDetailParam(int version, String code, String title) {
        this.version = version;
        this.code = code != null ? code : "";
        this.title = title != null ? title : "";
    }

    public IndexDetailParam(String code, String title) {
        this(VERSION, code, title);
    }

    private IndexDetailParam(Parcel in) {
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

    public static final Parcelable.Creator<IndexDetailParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public IndexDetailParam createFromParcel(Parcel in) {
            return new IndexDetailParam(in);
        }

        @Override
        public IndexDetailParam[] newArray(int size) {
            return new IndexDetailParam[size];
        }
    };
}
