package com.finaceplay.android.core.ui;

import android.content.Context;

/**
 * FinanceNavigator 的默认实现：全部经 Router 的页面级参数导航
 * （NavCore 打开目标页，未命中回退 Intent；参数模型始终携带）。
 */
public final class RouterNavigator implements FinanceNavigator {
    public static final RouterNavigator INSTANCE = new RouterNavigator();

    @Override
    public void openStockDetail(Context context, StockDetailParam param) {
        Router.openStockDetail(context, param);
    }

    @Override
    public void openFundDetail(Context context, FundDetailParam param) {
        Router.openWithParam(context, Router.ACT_FUND_DETAIL, param);
    }

    @Override
    public void openIndexDetail(Context context, IndexDetailParam param) {
        Router.openWithParam(context, Router.ACT_INDEX_DETAIL, param);
    }

    @Override
    public void openFuturesDetail(Context context, FuturesDetailParam param) {
        Router.openWithParam(context, Router.ACT_FUTURES_DETAIL, param);
    }

    @Override
    public void openOptionDetail(Context context, OptionDetailParam param) {
        Router.openWithParam(context, Router.ACT_OPTION_DETAIL, param);
    }

    @Override
    public void openTicker(Context context, TickerParam param) {
        Router.openTicker(context, param);
    }

    @Override
    public void openArticle(Context context, ArticleParam param) {
        Router.openArticle(context, param);
    }

    @Override
    public void openNotice(Context context, NoticeParam param) {
        Router.openNotice(context, param);
    }

    @Override
    public void openSearch(Context context, SearchParam param) {
        Router.openWithParam(context, Router.ACT_SEARCH, param);
    }
}
