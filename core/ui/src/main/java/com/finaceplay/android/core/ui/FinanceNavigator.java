package com.finaceplay.android.core.ui;

import android.content.Context;

/**
 * 跨 feature 跳转接口（位于 core:ui）：feature 模块只依赖此接口，
 * 具体实现由 Router 以字符串类名 Intent 完成（与 verifyArchitecture 的模块边界一致）。
 */
public interface FinanceNavigator {
    void openStock(Context context, String code, String title);

    /** 类型安全的页面级参数导航（模型快照经 Parcelable 传递）。 */
    void openStockDetail(Context context, StockDetailParam param);

    void openFund(Context context, String code, String title);

    void openIndex(Context context, String code, String title);

    void openFutures(Context context, String code, String title);

    void openOption(Context context, String code, String title);

    void openTicker(Context context, String thscode, String assetType, String title);

    void openArticle(Context context, String encodedSeq, String url, String title);

    void openNotice(Context context, String seq, String title, String url);

    void openSearch(Context context);
}
