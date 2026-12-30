package com.finaceplay.android.core.common;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central catalog of Finance backend endpoint definitions and their associated metadata.
 *
 * <p>Repositories and API clients use this catalog to reference supported product endpoints
 * consistently. It is not a general-purpose endpoint registry for unrelated host applications.
 */
public final class EndpointCatalog {
    private EndpointCatalog() {}

    /** 端点缓存档位：TTL 与 Web 查询策略的四档一一对应。 */
    public enum CacheTier {
        LONG_12H(12L * 3600_000L),
        HOUR_1H(3600_000L),
        FIVE_MIN(300_000L),
        REALTIME_15S(15_000L);

        public final long ttlMs;

        CacheTier(long ttlMs) {
            this.ttlMs = ttlMs;
        }
    }

    public static final class EndpointInfo {
        public final String domain;
        public final String path;
        public final String title;
        public final String page;
        public final String exampleQuery;
        /** 当前 API Key 返回 2004（上游 AI 客户端专用权限） */
        public final boolean restricted;
        /** 类型化缓存档位（与 Web 查询策略四档对应） */
        public final CacheTier cacheTier;

        public EndpointInfo(String domain, String path, String title, String page, String exampleQuery, boolean restricted) {
            this(domain, path, title, page, exampleQuery, restricted, EndpointCatalog.classify(path));
        }

        public EndpointInfo(String domain, String path, String title, String page, String exampleQuery, boolean restricted, CacheTier cacheTier) {
            this.domain = domain; this.path = path; this.title = title; this.page = page;
            this.exampleQuery = exampleQuery; this.restricted = restricted; this.cacheTier = cacheTier;
        }
    }

    public static final class DomainMeta {
        public final String key;
        public final String label;
        public final String description;
        public final int count;
        public final String icon;

        public DomainMeta(String key, String label, String description, int count, String icon) {
            this.key = key; this.label = label; this.description = description; this.count = count; this.icon = icon;
        }
    }

    public static final List<EndpointInfo> ENDPOINTS = buildEndpoints();
    public static final List<DomainMeta> DOMAINS = buildDomains();
    public static final Map<String, EndpointInfo> BY_PATH = indexByPath();

    /** 查表取端点缓存档位；未登记路径返回 null（调用方走 classify 回退）。 */
    public static CacheTier tierOf(String path) {
        if (path == null) return null;
        EndpointInfo info = BY_PATH.get(path);
        return info == null ? null : info.cacheTier;
    }

    /**
     * 旧版按路径猜测的分类规则（1:1 保留）：仅用于未登记/动态拼接路径的回退，
     * 以及 130 个目录端点的档位生成依据。登记路径一律以目录内 cacheTier 为准。
     */
    public static CacheTier classify(String path) {
        if (path == null) return CacheTier.REALTIME_15S;
        if (path.matches("(?s).*/calendar/.*") || path.contains("/tickers/list")) return CacheTier.LONG_12H;
        if (path.matches("(?s).*/financials/.*") || path.matches("(?s).*/portfolio/.*")
            || path.matches("(?s).*/profile/.*") || path.matches("(?s).*/managers/.*")) return CacheTier.HOUR_1H;
        if (path.contains("historical") || path.endsWith("/daily") || path.endsWith("/performance/nav")) return CacheTier.FIVE_MIN;
        return CacheTier.REALTIME_15S;
    }

    private static List<EndpointInfo> buildEndpoints() {
        List<EndpointInfo> list = new ArrayList<>();
        list.add(new EndpointInfo("a-share", "/api/a-share/auction/short-term-benchmark", "短线风向标竞价基准", "auction", "date=2026-08-14", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/auction/snapshot", "A股集合竞价快照", "auction", "thscodes=600519.SH,000001.SZ&stage=final", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/capital-flow/historical", "资金流向历史", "capital-flow", "thscode=600519.SH&interval=1d&start=1725148800000&end=1756684800000", true, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("a-share", "/api/a-share/capital-flow/intraday", "股票主力资金分钟序列", "capital-flow", "thscode=600519.SH&interval=1m&start=1795397460000&end=1795397460000", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/capital-flow/snapshot", "资金流向实时快照", "capital-flow", "thscode=600519.SH", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/corporate-actions/adjustment-factors", "除复权数据", "corporate-actions", "thscode=600519.SH", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/financials/balance-sheets", "资产负债表", "financials", "thscode=000858.SZ&period=quarterly", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("a-share", "/api/a-share/financials/balance-sheets-batch", "批量资产负债表", "financials", "thscodes=600519.SH,000858.SZ&period=annual&limit=4", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("a-share", "/api/a-share/financials/cash-flow-statements", "现金流量表", "financials", "thscode=600519.SH&period=annual&start=1577808000000&end=1735574400000", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("a-share", "/api/a-share/financials/cash-flow-statements-batch", "批量现金流量表", "financials", "thscodes=600519.SH,000858.SZ&period=annual&limit=4", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("a-share", "/api/a-share/financials/income-statements", "利润表", "financials", "thscode=600519.SH&period=annual&limit=3", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("a-share", "/api/a-share/financials/income-statements-batch", "批量利润表", "financials", "thscodes=600519.SH,000858.SZ&period=annual&limit=4", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("a-share", "/api/a-share/financials/indicators", "财务指标数据", "financial-indicators", "thscode=600519.SH&report=2026-3", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("a-share", "/api/a-share/high-frequency/historical", "高频历史", "high-frequency", "thscode=600519.SH&interval=1d&start=1788883200000&end=1788883200000", true, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("a-share", "/api/a-share/high-frequency/intraday", "单日高频分时", "high-frequency", "thscode=886042.TI&date=2026-09-09", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/ipo/calendar-list", "新股发行与申购", "a-share-ipo", "market=sh_sz&status=upcoming", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/prices/historical", "历史 K 线", "prices", "thscode=600519.SH&interval=1d&start=1716105600000&end=1747641600000&adjust=forward", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("a-share", "/api/a-share/prices/historical-batch", "批量历史 K 线", "prices", "thscodes=600519.SH,000001.SZ&interval=1d&start=1735660800000&end=1767196800000&adjust=forward", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("a-share", "/api/a-share/prices/snapshot", "行情快照", "prices", "thscodes=600519.SH,000001.SZ", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/abnormal-monitor-list", "异动股票", "abnormal-monitor", "state=current&page=1&size=30", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/anomaly-analysis-list", "个股异动原因列表", "anomaly-analysis", "tag_codes=LIMIT_UP,SHARP_FALL", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/anomaly-analysis-stock", "按股票查询个股异动原因", "anomaly-analysis", "thscodes=600519.SH,000001.SZ", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/auction-opportunity-dates", "集合竞价可选交易日期", "auction-opportunities", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/auction-stock-opportunities", "集合竞价个股机会筛选", "auction-opportunities", "date=2026-10-12&warn_types=68710&page=1&size=20", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/chip-shape-dates", "筹码形态可选日期", "chip-shape", "", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/chip-shape-stocks", "筹码形态股票筛选", "chip-shape", "shape=double_peak&date=2026-10-13&page=1&size=20", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/dragon-tiger-department-classic-record", "营业部经典战绩", "dragon-tiger-department", "department_id=Q1218139C1", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/dragon-tiger-department-history", "营业部历史上榜记录", "dragon-tiger-department", "department_id=Q1218139C1&page=1&size=30", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/dragon-tiger-list", "龙虎榜数据", "dragon-tiger-data", "board_type=org&date=2026-07-01", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/dragon-tiger-stock-institution", "个股机构交易详情", "dragon-tiger-institution", "thscode=301052.SZ&date=2026-10-12", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/hot-stock-list", "A股热股榜单", "hot-list-data", "period=day", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/hot-stock-list-history", "历史热股排行", "hot-list-data", "date=2026-06-21", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/hot-stock-rank-trend", "个股排名走势", "hot-list-data", "thscode=300034.SZ&start_date=2026-06-21&end_date=2026-07-01", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/limit-break-pool", "炸板股票池", "limit-up-data", "page=1&size=50&sort_field=open_times&sort_dir=desc", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/limit-down-pool", "跌停股票池", "limit-up-data", "page=1&size=50&sort_field=last_limit_time&sort_dir=desc", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/limit-up-ladder", "连板天梯", "limit-up-data", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/limit-up-pool", "涨停股票池", "limit-up-data", "page=1&size=50&sort_field=limit_up_time&sort_dir=desc", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/limit-up-statistics", "涨停强度与晋级统计", "limit-up-statistics", "date=2026-12-25", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/skyrocket-list", "飙升榜", "hot-list-data", "period=hour", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/special-data/turnover-prediction-snapshot", "市场成交额预测", "turnover-prediction", "", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/dump/market-dumps/adjustment-factors/download-url", "全市场复权因子下载链接", "market-dumps", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/dump/market-dumps/daily-k-10d/download-url", "最近 10 交易日日 K 下载链接", "market-dumps", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/dump/market-dumps/daily-k/download-url", "全市场 10 年日 K 下载链接", "market-dumps", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("a-share", "/api/a-share/valuations/snapshot", "估值数据", "valuations", "thscodes=600519.SH,000001.SZ", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/backtest/indicators", "基金回测可用指标", "fund-backtest", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/backtest/result", "基金在线回测", "fund-backtest", "thscode=000001.OF&buy_conditions=%7B%22indicator_code%22%3A%22rsi_pct%22%2C%22operator%22%3A%22%3E%22%2C%22value%22%3A0.5%7D&sell_conditions=%7B%22indicator_code%22%3A%22rsi_pct%22%2C%22operator%22%3A%22%3C%22%2C%22value%22%3A0.3%7D&buy_frequency_type=WEEKLY&max_buy_times=5&per_buy_amount=100", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/companies/detail", "基金公司详情", "fund-company", "company_id=00089990", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/corporate-actions/dividends", "基金分红记录", "fund-corporate-actions", "thscode=510300.SH", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/diagnostics/detail", "基金诊断详情", "fund-diagnostics", "thscode=510300.SH", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/etf-flow/net-inflow-historical", "宽基ETF申购净流入", "etf-net-flow", "", true, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("fund", "/api/fund/financials/balance-sheets", "基金资产负债表", "fund-financials", "thscode=510300.SH", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/financials/income-statements", "基金利润表", "fund-financials", "thscode=510300.SH", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/financials/indicators", "基金财务指标", "fund-financials", "thscode=510300.SH", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/holders/detail", "基金持有人结构", "fund-holders", "thscode=161725.SZ&merge_scope=all", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/holders/top", "基金前十大持有人", "fund-holders", "thscode=510300.SH&limit=10", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/managers/detail", "基金经理详情", "fund-managers", "manager_id=H000200384", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/managers/experience", "从业经历", "fund-managers", "manager_id=H000200384", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/managers/investment-style", "投资风格", "fund-managers", "manager_id=H000200384", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/managers/performance", "基金经理业绩", "fund-managers", "manager_id=H000200384&range=year", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/market/historical", "场内基金历史日线行情", "fund-market", "thscode=510300.SH&interval=1d&start=1626451200000&end=1784217600000", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("fund", "/api/fund/market/historical-batch", "场内基金批量历史日线行情", "fund-market", "thscodes=510300.SH,159915.SZ&interval=1d&start=1735660800000&end=1767196800000", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("fund", "/api/fund/market/snapshot", "场内基金行情快照", "fund-market", "thscode=510300.SH,161725.SZ", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/news/article-list", "基金资讯列表", "fund-news", "thscode=510300.SH&limit=20", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/offerings/list", "基金募集列表", "fund-offerings", "subscribe=active", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/performance/drawdowns", "基金最大回撤", "fund-performance", "thscode=510300.SH", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/performance/indicators-historical", "基金历史业绩指标", "fund-performance", "thscode=510300.SH&start=1735689600000&end=1767225599000", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("fund", "/api/fund/performance/nav", "基金净值", "fund-performance", "thscode=510300.SH&range=year&nav_type=unit", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("fund", "/api/fund/performance/nav-snapshot", "基金最新净值快照", "fund-performance", "thscodes=510300.SH%2C158001.SZ", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/performance/nav-volatility", "基金净值波动", "fund-performance", "thscodes=510300.SH%2C158001.SZ", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/performance/returns", "基金区间收益", "fund-performance", "thscode=510300.SH", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/portfolio/asset-allocation", "基金资产配置", "fund-portfolio", "thscode=510300.SH", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/portfolio/bond-history", "基金历史债券持仓", "fund-portfolio", "thscode=510300.SH&report_type=quarter&end_date=2026-06-30", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/portfolio/bond-report-dates", "基金债券持仓报告日期", "fund-portfolio", "thscode=510300.SH&report_type=quarter", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/portfolio/holdings", "基金重仓持仓", "fund-holdings", "thscode=025480.OF", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/portfolio/industry-allocation", "基金行业配置", "fund-portfolio", "thscode=510300.SH", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/portfolio/stock-history", "基金历史股票持仓", "fund-portfolio", "thscode=510300.SH&report_type=quarter&end_date=2026-06-30", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/portfolio/stock-report-dates", "基金股票持仓报告日期", "fund-portfolio", "thscode=510300.SH&report_type=quarter", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/profile/detail", "基金基本资料", "fund-profile", "thscode=025480.OF", false, CacheTier.HOUR_1H));
        list.add(new EndpointInfo("fund", "/api/fund/quota/list", "QDII额度列表", "fund-quota", "tab=%5B%22remen%22%5D&buy=true", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("fund", "/api/fund/quota/summary", "QDII额度汇总", "fund-quota", "tab=%5B%22nazhi100%22%5D", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/basis/historical", "期货历史基差", "futures-basis", "thscode=CU2702.SHF", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("futures", "/api/futures/basis/main-continuous-latest", "期货主连最新基差", "futures-basis", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/contracts/commodity-index-list", "商品指数合约列表", "futures-contracts-extended", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/contracts/detail", "期货合约详情", "futures-reference", "thscode=CU2701.SHF", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/contracts/list", "期货合约基础信息列表", "futures-reference", "limit=100&offset=0", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/contracts/main-continuous-list", "期货主连资料", "futures-contracts-extended", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/contracts/main-list", "期货主力合约", "futures-contracts-extended", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/contracts/secondary-main-list", "期货次主力合约", "futures-contracts-extended", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/fundamentals/indicators-historical", "期货F10宏观指标历史数据", "futures-fundamentals", "indicator_ids=2825232,2825233&start_date=2026-01-01&end_date=2026-09-01", true, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("futures", "/api/futures/positions/company-list", "期货公司列表", "futures-positions", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/positions/company-variety-daily", "期货公司品种日持仓", "futures-positions", "varieties=CU,AU&date=2026-12-25", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/positions/contract-daily", "期货公司合约日持仓", "futures-positions", "thscode=CU2702.SHF&variety=CU&date=2026-12-25", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/positions/contract-historical", "期货公司合约历史持仓", "futures-positions", "thscode=CU2701.SHF&variety=CU&company=国泰君安期货&start_date=2026-06-01", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("futures", "/api/futures/positions/variety-daily", "期货品种日持仓", "futures-positions", "date=2026-12-25", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/prices/daily", "期货K线", "futures-prices", "thscode=CU2702.SHF", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("futures", "/api/futures/prices/intraday", "期货分时", "futures-prices", "thscode=CU2702.SHF", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/varieties/list", "期货品种资料", "futures-varieties", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/variety-plates/list", "期货品种板块", "futures-variety-plates", "", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("futures", "/api/futures/warehouse-receipts/historical", "期货历史仓单", "futures-warehouse-receipts", "thscode=CU2701.SHF&start_date=2026-11-01&end_date=2026-12-25", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("hk-share", "/api/hk-share/ipo/application-list", "港股新股递表记录", "hk-share-ipo", "page=1", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("hk-share", "/api/hk-share/ipo/calendar-list", "港股认购与待上市日历", "hk-share-ipo", "status=subscribable", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("hk-share", "/api/hk-share/ipo/issue-detail", "港股新股发行详情", "hk-share-ipo", "issue_code=HK2636", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("index", "/api/a-share-index/baseinfo/new-concepts", "新增概念", "new-concepts", "page=1&size=15", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("index", "/api/a-share-index/capital-flow/intraday", "指数主力资金分时与分钟序列", "index-capital-flow", "thscode=000001.SH&interval=trend&start=1795397400000&end=1795397460000", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("index", "/api/a-share-index/catalog/ths-index-list", "指数列表", "a-share-index", "tag=cn_concept", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("index", "/api/a-share-index/constituents/ths-stock-list", "指数成分股", "a-share-index", "thscode=886042.TI", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("index", "/api/a-share-index/constituents/ths-index-list-by-stock", "个股反查所属行业/板块", "a-share-index", "thscode=000713.SZ,600519.SH,000000.SZ&type=industry", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("index", "/api/a-share-index/prices/historical", "指数历史 K 线", "a-share-index", "thscode=000001.SH&interval=1d&start=1716105600000&end=1747641600000", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("index", "/api/a-share-index/prices/historical-batch", "指数批量历史 K 线", "a-share-index", "thscodes=000001.SH,399001.SZ&interval=1d&start=1735660800000&end=1767196800000", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("index", "/api/a-share-index/prices/snapshot", "指数行情快照", "a-share-index", "thscodes=000001.SH,399001.SZ,886042.TI,881101.TI", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("meta", "/api/a-share/calendar/trading-days", "交易日历", "calendar", "start_date=20161027&end_date=20261027", false, CacheTier.LONG_12H));
        list.add(new EndpointInfo("meta", "/api/futures/calendar/session-timeline", "期货交易时间轴", "futures-session-timeline", "thscode=CU2702.SHF", false, CacheTier.LONG_12H));
        list.add(new EndpointInfo("meta", "/api/futures/calendar/trading-schedule", "期货交易日", "futures-calendar", "thscode=CU2701.SHF&start_date=2026-12-20&end_date=2026-12-31", false, CacheTier.LONG_12H));
        list.add(new EndpointInfo("meta", "/api/meta/tickers/list", "标的列表获取", "ticker-list", "asset_type=a-share&limit=20&offset=0", false, CacheTier.LONG_12H));
        list.add(new EndpointInfo("meta", "/api/meta/tickers/search", "标的检索", "ticker-search", "q=%E5%B9%B3%E5%AE%89&limit=20", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("meta", "/api/options/calendar/session-timeline", "期权交易时间轴", "options-session-timeline", "thscode=10012163.SH", false, CacheTier.LONG_12H));
        list.add(new EndpointInfo("news", "/api/news/anomaly/analysis", "日期范围异动解读", "news-anomaly-analysis", "begin_date=2026-12-03&end_date=2026-12-05", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/article/detail", "资讯详情", "news-article-detail", "client_type=WEB&encoded_seq=ec85927569519375fa0", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/events/search", "资讯事件库", "news-events", "query=%E6%B5%99%E6%B1%9F&search_param=event_name&size=1", true, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/flash/list", "快讯列表", "news-flash", "tag_id=21103&seq=0", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/flash/refresh", "快讯刷新", "news-flash", "tag_id=21103&seq=683302151&create_time_ms=1798246119000", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/notice/detail", "公告详情与解读", "news-notice", "seq=60233885", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/notice/list", "个股公告列表", "news-notice", "thscode=300033.SZ&ctime=0&limit=3&classify=all", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/stock/timeline-list", "个股分时新闻", "news-stock-timeline", "thscode=300033.SZ&offset=first", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("news", "/api/news/topic/hot-list", "热门深度专题", "news-topics", "limit=3", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("options", "/api/options/contracts/detail", "期权合约详情", "options-reference", "thscode=10012163.SH", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("options", "/api/options/contracts/list", "期权合约基础信息列表", "options-reference", "limit=100&offset=0", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("options", "/api/options/prices/daily", "期权K线", "options-prices", "thscode=IO2701-C-4000.CFE", false, CacheTier.FIVE_MIN));
        list.add(new EndpointInfo("options", "/api/options/prices/intraday", "期权分时", "options-prices", "thscode=10012163.SH&session=intraday", false, CacheTier.REALTIME_15S));
        list.add(new EndpointInfo("options", "/api/options/varieties/list", "期权品种资料", "options-varieties", "", false, CacheTier.REALTIME_15S));
        return Collections.unmodifiableList(list);
    }

    private static List<DomainMeta> buildDomains() {
        List<DomainMeta> list = new ArrayList<>();
        list.add(new DomainMeta("a-share", "A 股", "行情快照、历史 K 线、财务报表、估值、竞价、资金流、特色数据与全市场数据导出", 44, "LineChart"));
        list.add(new DomainMeta("fund", "公募基金", "净值业绩、持仓配置、经理持有人、回测、QDII 额度与募集", 36, "PieChart"));
        list.add(new DomainMeta("futures", "期货", "品种合约、分时日 K、持仓、基差、仓单与交易日程", 19, "CandlestickChart"));
        list.add(new DomainMeta("hk-share", "港股新股", "递表、认购与上市日历、发行详情", 3, "Rocket"));
        list.add(new DomainMeta("index", "指数与板块", "指数与板块目录、成分股、指数行情与资金流向", 8, "BarChart3"));
        list.add(new DomainMeta("meta", "公共基础数据", "标的检索、标的列表、交易日历与交易时段", 6, "Search"));
        list.add(new DomainMeta("news", "资讯事件", "快讯、公告、专题、异动解读、事件库与个股分时新闻", 9, "Newspaper"));
        list.add(new DomainMeta("options", "期权", "期权品种、合约与分时日 K 行情", 5, "Activity"));
        return Collections.unmodifiableList(list);
    }

    private static Map<String, EndpointInfo> indexByPath() {
        Map<String, EndpointInfo> map = new LinkedHashMap<>();
        for (EndpointInfo e : ENDPOINTS) map.put(e.path, e);
        return Collections.unmodifiableMap(map);
    }
}
