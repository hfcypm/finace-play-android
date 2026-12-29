package com.finaceplay.android.core.ui;

import android.content.Context;


/**
 * FinanceNavigator 的默认实现：全部走 Router（NavCore 驱动，Intent 回退）。
 * NavCore 在 FinacePlayApplication 中初始化；未初始化/未命中时 Router 自动回退。
 */
public final class RouterNavigator implements FinanceNavigator {
    public static final RouterNavigator INSTANCE = new RouterNavigator();

    @Override
    public void openStock(Context context, String code, String title) {
        Router.start(context, Router.ACT_STOCK, code, title);
    }

    @Override
    public void openStockDetail(Context context, StockDetailParam param) {
        Router.openStockDetail(context, param);
    }

    @Override
    public void openFund(Context context, String code, String title) {
        Router.start(context, Router.ACT_FUND_DETAIL, code, title);
    }

    @Override
    public void openIndex(Context context, String code, String title) {
        Router.start(context, Router.ACT_INDEX_DETAIL, code, title);
    }

    @Override
    public void openFutures(Context context, String code, String title) {
        Router.start(context, Router.ACT_FUTURES_DETAIL, code, title);
    }

    @Override
    public void openOption(Context context, String code, String title) {
        Router.start(context, Router.ACT_OPTION_DETAIL, code, title);
    }

    @Override
    public void openTicker(Context context, String thscode, String assetType, String title) {
        Router.openTicker(context, thscode, assetType, title);
    }

    @Override
    public void openArticle(Context context, String encodedSeq, String url, String title) {
        Router.openArticle(context, encodedSeq, url, title);
    }

    @Override
    public void openNotice(Context context, String seq, String title, String url) {
        Router.openNotice(context, seq, title, url);
    }

    @Override
    public void openSearch(Context context) {
        Router.start(context, Router.ACT_SEARCH);
    }
}
