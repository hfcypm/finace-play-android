package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 标的入口参数（Router 按 classify 分发成目标页参数）页的页面级参数模型（宿主层，见 core/ROUTER.md §10）：站内导航的类型安全快照。
 * 序列化布局：version -> thscode, assetType, title（只增尾部字段，演进时递增 VERSION）。
 */
public final class TickerParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String thscode;
    public final String assetType;
    public final String title;
    private TickerParam(int version, String thscode, String assetType, String title) {
        this.version = version;
        this.thscode = thscode != null ? thscode : "";
        this.assetType = assetType != null ? assetType : "";
        this.title = title != null ? title : "";
    }

    public TickerParam(String thscode, String assetType, String title) {
        this(VERSION, thscode, assetType, title);
    }

    private TickerParam(Parcel in) {
        int v = in.readInt();
        this.version = v;
        this.thscode = in.readString();
        this.assetType = in.readString();
        this.title = in.readString();
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(version);
        dest.writeString(thscode);
        dest.writeString(assetType);
        dest.writeString(title);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Parcelable.Creator<TickerParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public TickerParam createFromParcel(Parcel in) {
            return new TickerParam(in);
        }

        @Override
        public TickerParam[] newArray(int size) {
            return new TickerParam[size];
        }
    };
}
