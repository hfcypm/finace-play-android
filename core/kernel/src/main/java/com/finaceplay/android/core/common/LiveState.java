package com.finaceplay.android.core.common;

/**
 * Finance-facing presentation state retained for source compatibility.
 *
 * <p>The RESTRICTED status and direct ApiError mapping are Finance UI policy.
 * Generic hosts should use the neutral DataState<T, E> contract and map it to
 * their own presentation model at the application boundary.
 */
public final class LiveState<T> {
    public enum Status { IDLE, LOADING, LIVE, STALE, ERROR, RESTRICTED }

    public final T data;
    public final Status status;
    public final String error;
    /** 结构化错误（种类/信封码/request_id），供诊断与 UI 分流；error 为其文案兼容字段。 */
    public final ApiError apiError;
    public final boolean loading;
    public final Long updatedAt;
    public final boolean fresh;

    public LiveState(T data, Status status, String error, boolean loading, Long updatedAt) {
        this(data, status, error, null, loading, updatedAt);
    }

    public LiveState(T data, Status status, String error, ApiError apiError, boolean loading, Long updatedAt) {
        this.data = data;
        this.status = status;
        this.error = error;
        this.apiError = apiError;
        this.loading = loading;
        this.updatedAt = updatedAt;
        this.fresh = status == Status.LIVE;
    }

    public static <T> LiveState<T> idle(T fallback) {
        return new LiveState<>(fallback, Status.IDLE, null, false, null);
    }

    public static <T> LiveState<T> loading(T fallback) {
        return new LiveState<>(fallback, Status.LOADING, null, true, null);
    }

    public static <T> LiveState<T> live(T data, long updatedAt) {
        return new LiveState<>(data, Status.LIVE, null, false, updatedAt);
    }

    public static <T> LiveState<T> error(T fallback, ApiError e) {
        Status s = e != null && e.kind == ApiError.Kind.RESTRICTED ? Status.RESTRICTED : Status.ERROR;
        return new LiveState<>(fallback, s, e == null ? "接口请求失败" : e.getMessage(), e, false, null);
    }

    /** 刷新失败：保留上次成功数据，status=stale（restricted 时按权限受限展示、无旧数据语义由调用方决定）。 */
    public static <T> LiveState<T> stale(T data, ApiError e, Long updatedAt) {
        Status s = e != null && e.kind == ApiError.Kind.RESTRICTED ? Status.RESTRICTED : Status.STALE;
        return new LiveState<>(data, s, e == null ? null : e.getMessage(), e, false, updatedAt);
    }

    public LiveState<T> withLoading(boolean loading) {
        Status s = status == Status.LOADING && !loading && data != null && updatedAt != null ? Status.LIVE : status;
        return new LiveState<>(data, s, error, apiError, loading, updatedAt);
    }

    public interface Callback<T> {
        void onResult(LiveState<T> state);
    }
}
