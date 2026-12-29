package com.finaceplay.android.core.ui;

import android.content.Context;

/**
 * 跨 feature 跳转接口（位于 core:ui）：feature 模块只依赖此接口。
 *
 * <p>全部方法均为「页面级参数模型」签名（见 core/ROUTER.md §10）：字符串 (code, title)
 * 旧签名已全量迁移——标的入口用 {@link TickerParam} 由 Router 分类分发，
 * 详情/文章/公告/搜索用各自的参数模型，类型安全且可扩展（加字段不动签名）。
 * 深链等外部入口不走本接口，仍由清单 intent-filter + extras（RouteKeys）承接，
 * 页面消费时参数优先、extras 兜底。
 */
public interface FinanceNavigator {

    void openStockDetail(Context context, StockDetailParam param);

    void openFundDetail(Context context, FundDetailParam param);

    void openIndexDetail(Context context, IndexDetailParam param);

    void openFuturesDetail(Context context, FuturesDetailParam param);

    void openOptionDetail(Context context, OptionDetailParam param);

    /** 标的统一入口：按代码/类型分类到对应详情页。 */
    void openTicker(Context context, TickerParam param);

    void openArticle(Context context, ArticleParam param);

    void openNotice(Context context, NoticeParam param);

    void openSearch(Context context, SearchParam param);
}
