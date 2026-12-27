package com.finaceplay.android.core.ui;

import android.content.Context;
import android.content.Intent;

import com.finaceplay.android.core.common.RouteKeys;

/** FinanceNavigator 的默认实现：全部走 Router 字符串类名 Intent。 */
public final class RouterNavigator implements FinanceNavigator {
    public static final RouterNavigator INSTANCE = new RouterNavigator();

    @Override
    public void openStock(Context context, String code, String title) {
        Router.start(context, Router.ACT_STOCK, code, title);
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
        Intent i = Router.intent(context, Router.ACT_NOTICE);
        if (seq != null) i.putExtra(RouteKeys.EXTRA_SEQ, seq);
        if (title != null) i.putExtra(RouteKeys.EXTRA_TITLE, title);
        if (url != null) i.putExtra(RouteKeys.EXTRA_URL, url);
        context.startActivity(i);
    }

    @Override
    public void openSearch(Context context) {
        Router.start(context, Router.ACT_SEARCH);
    }
}
