package com.finaceplay.android.core.network;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.kernel.network.RequestLimiter;

/**
 * Finance compatibility adapter for the host-neutral RequestLimiter.
 *
 * <p>This class retains Finance defaults (60-second window, 512 tracked scopes,
 * system property configuration and ApiError mapping). New hosts should use
 * RequestLimiter directly and provide their own time, capacity and failures.
 */
public final class RequestBudget {

    /** Historical Finance failure mapping retained for existing API callers. */
    public interface ErrorFactory {
        ApiError rateLimited();
        ApiError budgetExhausted();
    }

    private static final ErrorFactory DEFAULT_FACTORY = new ErrorFactory() {
        @Override public ApiError rateLimited() {
            return new ApiError(ApiError.Kind.RATE, "服务端请求过于频繁，请稍后重试", 4001, null);
        }

        @Override public ApiError budgetExhausted() {
            return ApiError.classify(4001, null, 0, null);
        }
    };

    private final RequestLimiter<ApiError> limiter;

    public RequestBudget(int limit) {
        this(limit, DEFAULT_FACTORY);
    }

    public RequestBudget(int limit, ErrorFactory errorFactory) {
        ErrorFactory factory = errorFactory != null ? errorFactory : DEFAULT_FACTORY;
        this.limiter = new RequestLimiter<>(
                limit > 0 ? limit : 300,
                60_000L,
                512,
                System::currentTimeMillis,
                new RequestLimiter.FailureFactory<ApiError>() {
                    @Override public ApiError rateLimited(String scope, int currentLimit, long windowMillis) {
                        return factory.rateLimited();
                    }

                    @Override public ApiError capacityExceeded(int maxScopes) {
                        return factory.budgetExhausted();
                    }
                });
    }

    /** Updates the RPM limit immediately while preserving active window counts. */
    public void setLimit(int newLimit) {
        limiter.setLimit(newLimit);
    }

    public synchronized int limit() {
        return limiter.limit();
    }

    /** Reads the legacy Finance system property; new hosts should configure RequestLimiter explicitly. */
    public static RequestBudget fromEnvironment() {
        int limit = 300;
        String value = System.getProperty("finance.requestsPerMinute");
        if (value != null) {
            try {
                limit = Integer.parseInt(value.trim());
            } catch (Exception ignored) {
                // Invalid optional configuration falls back to the historical default.
            }
        }
        return new RequestBudget(limit);
    }

    public synchronized void take(String scope) throws ApiError {
        limiter.take(scope);
    }

    public synchronized void clear() {
        limiter.clear();
    }
}
