package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.network.FinanceApiClient;

import java.util.concurrent.Executor;

/**
 * 进程级服务定位器（无 DI 框架）：由 :app 的 Application 或首个 FinanceActivity 以主线程执行器初始化一次。
 * 持有唯一 FinanceApiClient / LiveStore / StockBoardClient，并复用各域仓库实例（与 Web 模块单例查询缓存一致）。
 */
public final class AppServices {
    private static volatile AppServices instance;

    private final EventLogger eventLogger = new EventLogger();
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

    private AppServices(Executor mainExecutor) {
        this.client = new FinanceApiClient(new com.finaceplay.android.core.network.OkHttpTransport(),
            com.finaceplay.android.core.network.RequestBudget.fromEnvironment(), eventLogger);
        this.store = new LiveStore(mainExecutor);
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

    public static AppServices init(Executor mainExecutor) {
        AppServices local = instance;
        if (local == null) {
            synchronized (AppServices.class) {
                local = instance;
                if (local == null) {
                    local = new AppServices(mainExecutor);
                    instance = local;
                }
            }
        }
        return local;
    }

    public static AppServices get() {
        AppServices local = instance;
        if (local == null) {
            local = init(Runnable::run);
        }
        return local;
    }

    public FinanceApiClient client() { return client; }
    public EventLogger eventLogger() { return eventLogger; }
    /** 设置页 RPM 热生效（同时持久化由调用方负责）。 */
    public void applyRequestsPerMinute(int limit) { client.setRequestsPerMinute(limit); }
    public LiveStore store() { return store; }
    public StockBoardClient board() { return board; }
    public MarketRepository market() { return market; }
    public StockRepository stock() { return stock; }
    public IndicesRepository indices() { return indices; }
    public FundRepository fund() { return fund; }
    public DerivativesRepository derivatives() { return derivatives; }
    public SpecialsRepository specials() { return specials; }
    public NewsRepository news() { return news; }
    public MetaRepository meta() { return meta; }
    public NoticePdfClient noticePdf() { return noticePdf; }

    public void invalidateAll() {
        store.invalidateAll();
        board.invalidateAll();
    }
}
