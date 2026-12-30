package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.EventLogger;
import com.finaceplay.android.core.network.FinanceApiClient;

import java.util.concurrent.Executor;

/**
 * 进程级服务门面（P1 重构后）：唯一装配点是 :app 的 Application 调用
 * {@link #init(Executor)} 创建 {@link AppContainer}；页面经 FinanceActivity
 * 的 {@code services()} 取本门面，全部委托组合根。
 * 不再提供静默懒初始化，未初始化直接失败，避免主线程执行器语义被错误兜底。
 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class AppServices {

    private static volatile AppServices instance;

    private final AppContainer container;

    private AppServices(AppContainer container) {
        this.container = container;
    }

    /**
     * 初始化进程级服务容器。应由 Application.onCreate 在任何页面访问服务前调用。
     * 双重检查锁保证并发首次访问时只创建一个容器；后续调用返回既有实例，
     * 不会用新的 Executor 或配置替换已经建立的依赖图。
     *
     * @param mainExecutor 用于将 LiveState 结果回调派发到主线程的执行器
     * @return 当前进程唯一的服务门面
     */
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

    /**
     * 获取已初始化的服务门面。此方法不负责初始化，避免在未知线程或错误生命周期
     * 中隐式创建主线程执行器及网络依赖；调用前必须完成 {@link #init(Executor)}。
     *
     * @return 已创建的进程级服务门面
     * @throws IllegalStateException Application 尚未完成初始化时抛出
     */
    public static AppServices get() {
        AppServices local = instance;
        if (local == null) {
            throw new IllegalStateException(
                "AppServices not initialized; Application.onCreate must call AppServices.init first");
        }
        return local;
    }

    /** 返回组合根，供宿主启动、设置或诊断层访问完整依赖集合。 */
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

    /** 清除当前 Finance 数据层的缓存与行情板聚合缓存。 */
    public void invalidateAll() {
        container.invalidateAll();
    }
}
