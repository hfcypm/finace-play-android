package com.finaceplay.android.core.kernel.state;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * Domain-neutral immutable state for an asynchronous data value.
 *
 * <p>The kernel deliberately does not define error codes, localized messages,
 * permission states, retry policy, or UI presentation. The host chooses the
 * error type through {@code E} and maps this state to its own presentation
 * model at the application boundary.
 *
 * @param <T> type of the retained or successfully loaded data
 * @param <E> host-owned error representation; may be an exception, value object,
 *            or another application-specific type
 */
public final class DataState<T, E> {

    /** Lifecycle-neutral data states; authorization and product states belong to the host. */
    public enum Status {
        IDLE,
        LOADING,
        SUCCESS,
        STALE,
        ERROR
    }

    /** Current or last-known data, including fallback data supplied by the host. */
    public final @Nullable T data;

    /** Current state of the data request. */
    public final Status status;

    /** Host-defined failure value; null when no failure is associated with the state. */
    public final @Nullable E failure;

    /** Whether a request is currently in progress. */
    public final boolean loading;

    /** Time of the last successful data update, in milliseconds since the epoch. */
    public final @Nullable Long updatedAt;

    /** True only when the state represents a successful, non-stale value. */
    public final boolean fresh;

    private DataState(@Nullable T data, Status status, @Nullable E failure, boolean loading, @Nullable Long updatedAt) {
        this.data = data;
        this.status = Objects.requireNonNull(status, "status");
        this.failure = failure;
        this.loading = loading;
        this.updatedAt = updatedAt;
        this.fresh = status == Status.SUCCESS;
    }

    /** Creates an initial state with optional host-provided fallback data. */
    public static <T, E> DataState<T, E> idle(@Nullable T fallback) {
        return new DataState<>(fallback, Status.IDLE, null, false, null);
    }

    /** Creates a loading state while retaining optional host-provided fallback data. */
    public static <T, E> DataState<T, E> loading(@Nullable T fallback) {
        return new DataState<>(fallback, Status.LOADING, null, true, null);
    }

    /** Creates a successful state and records the time at which the value was updated. */
    public static <T, E> DataState<T, E> success(@Nullable T data, long updatedAt) {
        return new DataState<>(data, Status.SUCCESS, null, false, updatedAt);
    }

    /** Creates an error state without imposing a message or error taxonomy. */
    public static <T, E> DataState<T, E> error(@Nullable T fallback, E failure) {
        return new DataState<>(fallback, Status.ERROR, failure, false, null);
    }

    /** Creates a stale state that retains the last successful data after a failed refresh. */
    public static <T, E> DataState<T, E> stale(@Nullable T data, E failure, @Nullable Long updatedAt) {
        return new DataState<>(data, Status.STALE, failure, false, updatedAt);
    }

    /** Returns a copy with the requested loading flag and all other state preserved. */
    public DataState<T, E> withLoading(boolean loading) {
        return new DataState<>(data, status, failure, loading, updatedAt);
    }

    /** Host-neutral callback contract for receiving state updates. */
    public interface Callback<T, E> {
        void onResult(DataState<T, E> state);
    }
}
