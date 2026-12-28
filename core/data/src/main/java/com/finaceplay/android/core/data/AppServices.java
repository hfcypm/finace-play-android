package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.network.FinanceApiClient;

import java.util.concurrent.Executor;

/**
 * 进程级服务门面（P1 重构后）：唯一装配点是 :app 的 Application 调用
 * {@link #init(Executor)} 创建 {@link AppContainer}；页面经 FinanceActivity
 * 的 {@code services()} 取本门面，全部委托组合根。
 * 不再提供静默懒初始化，未初始化直接失败，避免主线程执行器语义被错误兜底。
 */
public final class AppServices {

    private static volatile AppServices instance;

    private final AppContainer container;

    private AppServices(AppContainer container) {
        this.container = container;
    }

    public static AppServices init(Executor mainExecutor) {
        AppServices local = instance;
        if (local == null) {
            synchronized (AppServices.class) {
                local = instance;
                if (local == null) {
                    local = new AppServices(new AppContainer(mainExecutor));
                    instance = local;
                }
            }
        }
        return local;
    }

    public static AppServices get() {
        AppServices local = instance;
        if (local == null) {
            throw new IllegalStateException(
                "AppServices not initialized; Application.onCreate must call AppServices.init first");
        }
        return local;
    }

    public AppContainer container() {
        return container;
    }

    public EventLogger eventLogger() {
        return container.eventLogger();
    }

    public FinanceApiClient client() {
        return container.client();
    }

    public LiveStore store() {
        return container.store();
    }

    public StockBoardClient board() {
        return container.board();
    }

    public MarketRepository market() {
        return container.market();
    }

    public StockRepository stock() {
        return container.stock();
    }

    public IndicesRepository indices() {
        return container.indices();
    }

    public FundRepository fund() {
        return container.fund();
    }

    public DerivativesRepository derivatives() {
        return container.derivatives();
    }

    public SpecialsRepository specials() {
        return container.specials();
    }

    public NewsRepository news() {
        return container.news();
    }

    public MetaRepository meta() {
        return container.meta();
    }

    public NoticePdfClient noticePdf() {
        return container.noticePdf();
    }

    /** 设置页 RPM 热生效（同时持久化由调用方负责）。 */
    public void applyRequestsPerMinute(int limit) {
        container.applyRequestsPerMinute(limit);
    }

    public void invalidateAll() {
        container.invalidateAll();
    }
}
