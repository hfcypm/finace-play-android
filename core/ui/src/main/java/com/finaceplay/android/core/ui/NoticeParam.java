package com.finaceplay.android.core.ui;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import io.navcore.router.PageParam;

/**
 * 公告详情页的页面级参数模型（宿主层，见 core/ROUTER.md §10）：站内导航的类型安全快照。
 * 序列化布局：version -> seq, title, url（只增尾部字段，演进时递增 VERSION）。
 */
public final class NoticeParam implements PageParam {

    public static final int VERSION = 1;

    public final int version;
    public final String seq;
    public final String title;
    public final String url;
    private NoticeParam(int version, String seq, String title, String url) {
        this.version = version;
        this.seq = seq != null ? seq : "";
        this.title = title != null ? title : "";
        this.url = url != null ? url : "";
    }

    public NoticeParam(String seq, String title, String url) {
        this(VERSION, seq, title, url);
    }

    private NoticeParam(Parcel in) {
        int v = in.readInt();
        this.version = v;
        this.seq = in.readString();
        this.title = in.readString();
        this.url = in.readString();
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeInt(version);
        dest.writeString(seq);
        dest.writeString(title);
        dest.writeString(url);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Parcelable.Creator<NoticeParam> CREATOR = new Parcelable.Creator<>() {
        @Override
        public NoticeParam createFromParcel(Parcel in) {
            return new NoticeParam(in);
        }

        @Override
        public NoticeParam[] newArray(int size) {
            return new NoticeParam[size];
        }
    };
}
