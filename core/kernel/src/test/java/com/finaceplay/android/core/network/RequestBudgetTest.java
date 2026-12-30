package com.finaceplay.android.core.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import com.finaceplay.android.core.common.ApiError;

import org.junit.Test;

public class RequestBudgetTest {

    @Test
    public void financeAdapterPreservesRateLimitErrorContract() throws Exception {
        RequestBudget budget = new RequestBudget(1);
        budget.take("credential-scope");

        ApiError failure = assertThrows(ApiError.class, () -> budget.take("credential-scope"));
        assertEquals(ApiError.Kind.RATE, failure.kind);
        assertEquals(Integer.valueOf(4001), failure.code);
    }

    @Test
    public void financeAdapterPreservesHotLimitUpdate() throws Exception {
        RequestBudget budget = new RequestBudget(3);
        budget.take("scope");
        budget.take("scope");
        budget.setLimit(1);

        ApiError failure = assertThrows(ApiError.class, () -> budget.take("scope"));
        assertEquals(ApiError.Kind.RATE, failure.kind);
        assertEquals(1, budget.limit());
    }
}
