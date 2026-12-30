package com.finaceplay.android.core.data;

import com.finaceplay.android.core.common.Endpoints;

import com.finaceplay.android.core.common.ApiError;
import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.common.Fields;
import com.finaceplay.android.core.model.DomainQuotes;
import com.finaceplay.android.core.model.MarketModels;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 全市场聚合（1:1 移植服务端 server/board.ts + api/stock-board 路由）：
 * 动态分页（单页 1000、上限 64 页、最多 3 路并发）、完整性校验（总数一致、页长、去重）、
 * 按凭据摘要隔离的进程内缓存（行情 15s、名称 12h、最多 16 项）与同键 pending 合并。
 * mode: full 合并中文名；names 全市场代码名称目录；breadth 仅返回涨跌分布。
 
 *
 * Finance 产品数据层：负责本域查询参数、Finance endpoint、响应映射与 LiveState/LiveStore 的协调。该类型可依赖 Finance 产品模型和缓存策略，但不是可脱离 Finance API 的通用 Framework API；跨项目复用时应由宿主实现自己的业务 Repository。
 */
public final class StockBoardClient {

    public interface PageReader {
        JsonElement readPage(int offset, int limit) throws ApiError;
    }

    static final class Page {
        List<JsonElement> item = new ArrayList<>();
        Integer total;
    }

    private static ApiError incomplete() {
        return new ApiError(ApiError.Kind.CONTRACT, "全市场分页缺失、重复或数据发生变动，请重新获取");
    }

    private static Page parsePage(JsonElement data) throws ApiError {
        if (data == null || !data.isJsonObject()) throw incomplete();
        JsonObject o = data.getAsJsonObject();
        JsonElement itemEl = o.has("item") ? o.get("item") : null;
        if (itemEl == null || !itemEl.isJsonArray()) throw incomplete();
        Page p = new Page();
        for (JsonElement e : itemEl.getAsJsonArray()) {
            if (!e.isJsonObject()) throw incomplete();
            String code = Fields.asStr(Fields.get(e, "thscode")).trim();
            if (code.isEmpty()) throw incomplete();
            p.item.add(e);
        }
        if (o.has("total") && !o.get("total").isJsonNull()) {
            JsonElement t = o.get("total");
            if (t.isJsonPrimitive() && t.getAsJsonPrimitive().isNumber()) {
                double d = t.getAsDouble();
                if (d < 0 || d != Math.floor(d)) throw incomplete();
                p.total = (int) d;
            } else if (t.isJsonPrimitive() && t.getAsJsonPrimitive().isString()
                && t.getAsString().matches("\\d+")) {
                p.total = Integer.parseInt(t.getAsString());
            } else {
                throw incomplete();
            }
        }
        return p;
    }

    /**
     * With a declared total use bounded parallelism (3 workers). Otherwise require an explicit short final page.
     */
    public static List<JsonElement> allPages(PageReader read) throws ApiError {
        return allPages(read, 1000);
    }

    public static List<JsonElement> allPages(PageReader read, int size) throws ApiError {
        ExecutorService pool = Executors.newFixedThreadPool(3, r -> {
            Thread t = new Thread(r, "board-page");
            t.setDaemon(true);
            return t;
        });
        try {
            return allPages(read, size, pool);
        } finally {
            pool.shutdownNow();
        }
    }

    /** 使用外部长寿命页池的版本（实例路径，避免每次全市场拉取新建/销毁线程池）。 */
    static List<JsonElement> allPages(PageReader read, int size, ExecutorService pool) throws ApiError {
        final int maxPages = 64;
        Page first = parsePage(read.readPage(0, size));
        if (first.item.size() > size) throw incomplete();
        List<List<JsonElement>> pages = new ArrayList<>();
        pages.add(first.item);
        Integer total = first.total;
        if (total != null) {
            int count = (int) Math.ceil((double) total / size);
            if (count > maxPages || first.item.size() != Math.min(size, total)) throw incomplete();
            for (int i = 1; i < count; i++) pages.add(null);
            AtomicInteger next = new AtomicInteger(1);
            try {
                List<CompletableFuture<Void>> workers = new ArrayList<>();
                for (int w = 0; w < 3; w++) {
                    workers.add(CompletableFuture.runAsync(() -> {
                        try {
                            while (true) {
                                int index = next.getAndIncrement();
                                if (index >= count) return;
                                Page current = parsePage(read.readPage(index * size, size));
                                if (current.total != null && !current.total.equals(total)) throw incomplete();
                                int expected = Math.min(size, total - index * size);
                                if (current.item.size() != expected) throw incomplete();
                                synchronized (pages) {
                                    pages.set(index, current.item);
                                }
                            }
                        } catch (ApiError e) {
                            throw new CompletionExceptionWrapper(e);
                        }
                    }, pool));
                }
                for (CompletableFuture<Void> f : workers) {
                    try {
                        f.join();
                    } catch (Exception e) {
                        Throwable cause = e;
                        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
                        pool.shutdownNow();
                        if (cause instanceof ApiError ae) throw ae;
                        throw incomplete();
                    }
                }
            } finally {
                // 页池由实例长寿命持有（静态入口版本才负责关闭在 finally 中新建的池），此处不关闭。
            }
        } else {
            while (!pages.isEmpty() && pages.get(pages.size() - 1).size() == size) {
                if (pages.size() >= maxPages) throw incomplete();
                Page p = parsePage(read.readPage(pages.size() * size, size));
                if (p.item.size() > size) throw incomplete();
                pages.add(p.item);
            }
        }
        List<JsonElement> items = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (List<JsonElement> page : pages) {
            if (page == null) throw incomplete();
            for (JsonElement row : page) {
                String code = Fields.asStr(Fields.get(row, "thscode"));
                if (!seen.add(code)) throw incomplete();
                items.add(row);
            }
        }
        if (items.isEmpty()) throw incomplete();
        return items;
    }

    private static final class CompletionExceptionWrapper extends RuntimeException {
        CompletionExceptionWrapper(ApiError e) { super(e); }
    }

    // ---- 实例缓存（凭据隔离 + pending 合并 + 16 项上限淘汰） ----

    private static final class Entry {
        List<JsonElement> rows;
        long fetchedAt;
        CompletableFuture<Entry> pending;
    }

    private final com.finaceplay.android.core.network.FinanceApiClient client;
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();
    // 有界长寿命池替代此前无上限 cached pool 与每次新建的页池：快照 IO 6 线程、页拉取 3 线程。
    private final ExecutorService io = Executors.newFixedThreadPool(6, r -> {
        Thread t = new Thread(r, "board-io");
        t.setDaemon(true);
        return t;
    });
    private final ExecutorService pagePool = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "board-page");
        t.setDaemon(true);
        return t;
    });

    public StockBoardClient(com.finaceplay.android.core.network.FinanceApiClient client) {
        this.client = client;
    }

    private Entry snapshot(boolean names) throws ApiError {
        String key = ApiSession.credentialScope() + (names ? ":names" : ":board");
        long ttl = names ? 43_200_000L : 15_000L;
        long now = System.currentTimeMillis();
        Entry entry;
        synchronized (cache) {
            Entry hit = cache.get(key);
            if (hit != null && hit.rows != null && now - hit.fetchedAt < ttl) return hit;
            if (hit != null && hit.pending != null) {
                entry = hit;
            } else {
                if (hit == null && cache.size() >= 16) {
                    String victim = null;
                    for (Map.Entry<String, Entry> e : cache.entrySet()) {
                        if (e.getValue().pending == null) { victim = e.getKey(); break; }
                    }
                    if (victim == null) throw ApiError.classify(4001, null, 0, null);
                    cache.remove(victim);
                }
                entry = hit != null ? hit : new Entry();
                cache.put(key, entry);
                final Entry target = entry;
                final String cacheKey = key;
                target.pending = CompletableFuture.supplyAsync(() -> {
                    try {
                        List<JsonElement> rows = fetchAll(names);
                        List<JsonElement> mapped = rows;
                        if (names) {
                            mapped = new ArrayList<>(rows.size());
                            for (JsonElement row : rows) {
                                JsonObject o = new JsonObject();
                                String code = Fields.asStr(Fields.get(row, "thscode"));
                                String ticker = Fields.asStr(Fields.get(row, "ticker"));
                                o.addProperty("thscode", code);
                                o.addProperty("ticker", ticker.isEmpty() ? code.split("\\.")[0] : ticker);
                                o.addProperty("name", Fields.asStr(Fields.get(row, "name")));
                                mapped.add(o);
                            }
                        }
                        synchronized (cache) {
                            target.rows = mapped;
                            target.fetchedAt = System.currentTimeMillis();
                            target.pending = null;
                        }
                        return target;
                    } catch (ApiError e) {
                        synchronized (cache) {
                            target.pending = null;
                            if (target.rows == null) cache.remove(cacheKey, target);
                        }
                        throw new CompletionExceptionWrapper(e);
                    }
                }, io);
            }
        }
        try {
            synchronized (cache) {
                if (entry.rows != null && System.currentTimeMillis() - entry.fetchedAt < ttl
                    && entry.pending == null) {
                    return entry;
                }
            }
            return entry.pending.join();
        } catch (Exception e) {
            Throwable cause = e;
            while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
            if (cause instanceof ApiError ae) throw ae;
            // 已有旧快照时由上层 LiveStore 进入 stale；此处无可用数据则按契约错误抛出
            synchronized (cache) {
                if (entry.rows != null) return entry;
            }
            throw incomplete();
        }
    }

    private List<JsonElement> fetchAll(boolean names) throws ApiError {
        String path = names ? Endpoints.API_META_TICKERS_LIST : Endpoints.API_A_SHARE_PRICES_SNAPSHOT;
        return allPages((offset, limit) -> {
            java.util.Map<String, Object> params = new java.util.LinkedHashMap<>();
            params.put("limit", limit);
            params.put("offset", offset);
            if (names) params.put("asset_type", "a-share");
            return client.getData(path, params);
        }, 1000, pagePool);
    }

    /** mode=full：全市场快照并合并中文名称（对应 stockBoard full）。 */
    public JsonObject fullData() throws ApiError {
        Entry board = snapshot(false);
        Entry names = snapshot(true);
        Map<String, String> lookup = new java.util.HashMap<>();
        if (names.rows != null) {
            for (JsonElement r : names.rows) {
                lookup.put(Fields.asStr(Fields.get(r, "thscode")), Fields.asStr(Fields.get(r, "name")));
            }
        }
        JsonArray item = new JsonArray();
        if (board.rows != null) {
            for (JsonElement row : board.rows) {
                JsonObject copy;
                if (row.isJsonObject()) {
                    copy = row.getAsJsonObject().deepCopy();
                } else {
                    copy = new JsonObject();
                }
                String code = Fields.asStr(Fields.get(row, "thscode"));
                String name = lookup.get(code);
                if (name == null || name.isEmpty()) {
                    String existing = Fields.asStr(Fields.get(row, "name"));
                    name = !existing.isEmpty() ? existing : code.split("\\.")[0];
                }
                copy.addProperty("name", name);
                item.add(copy);
            }
        }
        JsonObject data = new JsonObject();
        data.addProperty("total", item.size());
        data.addProperty("fetchedAt", board.fetchedAt);
        data.add("item", item);
        return data;
    }

    /** mode=names：{ total, item:[{thscode,ticker,name}], fetchedAt } */
    public JsonObject namesData() throws ApiError {
        Entry e = snapshot(true);
        JsonArray item = new JsonArray();
        if (e.rows != null) for (JsonElement r : e.rows) item.add(r);
        JsonObject data = new JsonObject();
        data.addProperty("total", item.size());
        data.add("item", item);
        data.addProperty("fetchedAt", e.fetchedAt);
        return data;
    }

    /** mode=breadth：{ up, down, flat, unavailable, total, fetchedAt }，不下发明细。 */
    public DomainQuotes.Breadth breadth() throws ApiError {
        Entry e = snapshot(false);
        List<MarketModels.Quote> quotes = new ArrayList<>();
        if (e.rows != null) {
            JsonObject wrap = new JsonObject();
            JsonArray arr = new JsonArray();
            for (JsonElement r : e.rows) arr.add(r);
            wrap.add("item", arr);
            JsonObject env = new JsonObject();
            env.add("data", wrap);
            quotes = DomainQuotes.normalizeSnapshot(env);
        }
        DomainQuotes.Breadth b = DomainQuotes.marketBreadth(quotes);
        return b;
    }

    public long breadthFetchedAt() {
        // breadth 快照时间由 breadth() 的 Entry 提供；此处不单独暴露（UI 使用快照 fetchedAt 字段经 names/full）。
        return 0;
    }

    public Map<String, String> namesMap() throws ApiError {
        Entry e = snapshot(true);
        Map<String, String> map = new java.util.HashMap<>();
        if (e.rows != null) {
            for (JsonElement r : e.rows) {
                map.put(Fields.asStr(Fields.get(r, "thscode")), Fields.asStr(Fields.get(r, "name")));
            }
        }
        return map;
    }

    public void invalidateAll() {
        cache.clear();
    }
}
