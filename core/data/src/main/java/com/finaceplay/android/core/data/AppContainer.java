package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.finaceplay.android.core.network.OkHttpTransport;
import com.finaceplay.android.core.network.RequestBudget;

import java.util.concurrent.Executor;

/**
 * 应用组合根（P1）：由 :app 的 Application 唯一创建，持有进程内单例的
 * EventLogger、FinanceApiClient、LiveStore、StockBoardClient 与全部领域仓库。
 * 页面经 FinanceActivity 从 Application 取得 AppServices 门面，内部一律委托本类，
 * 不再存在“任意位置首次调用即懒初始化”的隐式装配。
 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class AppContainer {

    private final EventLogger eventLogger;
    private final FinanceApiClient client;
    private final LiveStore store;
    private final StockBoardClient board;
    private final MarketRepository market;
    private final StockRepository stock;
    private final IndicesRepository indices;
    private final FundRepository fund;
    private final DerivativesRepository derivatives;
    private final SpecialsRepository specials;
    private final NewsRepository news;
    private final MetaRepository meta;
    private final NoticePdfClient noticePdf;

    public AppContainer(Executor mainExecutor) {
        this(mainExecutor, new EventLogger());
    }

    public AppContainer(Executor mainExecutor, EventLogger eventLogger) {
        this.eventLogger = eventLogger == null ? EventLogger.NOOP : eventLogger;
        this.client = new FinanceApiClient(new OkHttpTransport(),
            RequestBudget.fromEnvironment(), this.eventLogger);
        this.store = new LiveStore(mainExecutor, this.eventLogger);
        this.board = new StockBoardClient(client);
        this.market = new MarketRepository(client, store, board);
        this.stock = new StockRepository(client, store, board);
        this.indices = new IndicesRepository(client, store, board);
        this.fund = new FundRepository(client, store, board);
        this.derivatives = new DerivativesRepository(client, store, board);
        this.specials = new SpecialsRepository(client, store, board);
        this.news = new NewsRepository(client, store, board);
        this.meta = new MetaRepository(client, store, board);
        this.noticePdf = new NoticePdfClient(client);
    }

    public EventLogger eventLogger() {
        return eventLogger;
    }

    public FinanceApiClient client() {
        return client;
    }

    public LiveStore store() {
        return store;
    }

    public StockBoardClient board() {
        return board;
    }

    public MarketRepository market() {
        return market;
    }

    public StockRepository stock() {
        return stock;
    }

    public IndicesRepository indices() {
        return indices;
    }

    public FundRepository fund() {
        return fund;
    }

    public DerivativesRepository derivatives() {
        return derivatives;
    }

    public SpecialsRepository specials() {
        return specials;
    }

    public NewsRepository news() {
        return news;
    }

    public MetaRepository meta() {
        return meta;
    }

    public NoticePdfClient noticePdf() {
        return noticePdf;
    }

    /** 设置页 RPM 热生效。 */
    public void applyRequestsPerMinute(int limit) {
        client.setRequestsPerMinute(limit);
    }

    public void invalidateAll() {
        store.invalidateAll();
        board.invalidateAll();
    }
}
