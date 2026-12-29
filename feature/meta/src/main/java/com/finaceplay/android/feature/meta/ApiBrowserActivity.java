package com.finaceplay.android.feature.meta;

import com.finaceplay.android.core.ui.RoutePaths;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.finaceplay.android.core.common.EndpointCatalog;
import com.finaceplay.android.core.ui.DisplayRow;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.RowAdapter;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.core.network.FinanceApiClient;
import com.finaceplay.android.feature.meta.databinding.ActivityApiBrowserBinding;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * API 浏览器（对应 Web `/api`）：按域分组列出 130 个接口，点选填入路径与示例查询串，
 * 「发送请求」走与全站相同的代理校验（FinanceApiClient），响应 JSON 原样展示；
 * 「复制 cURL / 复制链接」生成等价命令（占位域名替换为当前 base URL）。
 */
@Route(path = RoutePaths.API_BROWSER, name = "接口调试")
public final class ApiBrowserActivity extends FinanceActivity {
    private ActivityApiBrowserBinding binding;
    private RowAdapter adEndpoints;
    private String selectedPath = "";
    private final List<EndpointCatalog.EndpointInfo> shown = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityApiBrowserBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("API 浏览器");

        List<String> domains = new ArrayList<>();
        domains.add("全部域");
        for (EndpointCatalog.DomainMeta d : EndpointCatalog.DOMAINS) domains.add(d.label);
        binding.spinnerDomain.setAdapter(new ArrayAdapter<>(this,
            com.finaceplay.android.core.designsystem.R.layout.fp_spinner_item, domains));
        binding.spinnerDomain.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                applyDomainFilter(position == 0 ? "" : EndpointCatalog.DOMAINS.get(position - 1).key);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });

        adEndpoints = new RowAdapter((row, pos) -> {
            if (row.tag instanceof EndpointCatalog.EndpointInfo e) {
                selectedPath = e.path;
                binding.etApiParams.setText(e.exampleQuery == null ? "" : e.exampleQuery);
                binding.tvApiHint.setText(e.domain + " · " + e.title + (e.restricted ? " · 受限接口（需更高权限）" : ""));
            }
        });
        binding.listEndpoints.setLayoutManager(new LinearLayoutManager(this));
        binding.listEndpoints.setAdapter(adEndpoints);

        binding.btnApiSend.setOnClickListener(v -> sendRequest());
        binding.btnApiCopyCurl.setOnClickListener(v -> {
            if (selectedPath.isEmpty()) return;
            Ui.copy(this, buildCurl(), "cURL");
        });
        binding.btnApiCopyLink.setOnClickListener(v -> {
            if (selectedPath.isEmpty()) return;
            Ui.copy(this, buildUrl(), "链接");
        });

        applyDomainFilter("");
    }

    private void applyDomainFilter(String domainKey) {
        shown.clear();
        List<DisplayRow> rows = new ArrayList<>();
        String lastDomain = "";
        for (EndpointCatalog.EndpointInfo e : EndpointCatalog.ENDPOINTS) {
            if (!domainKey.isEmpty() && !domainKey.equals(e.domain)) continue;
            shown.add(e);
            if (!e.domain.equals(lastDomain)) {
                lastDomain = e.domain;
                rows.add(new DisplayRow(domainLabel(e.domain), "", "", DisplayRow.Tone.ACCENT));
            }
            DisplayRow r = new DisplayRow(e.path, e.title, e.restricted ? "受限" : "",
                e.restricted ? DisplayRow.Tone.GOLD : DisplayRow.Tone.FLAT);
            r.tag = e;
            rows.add(r);
        }
        adEndpoints.setRows(rows);
    }

    private static String domainLabel(String key) {
        for (EndpointCatalog.DomainMeta d : EndpointCatalog.DOMAINS) if (d.key.equals(key)) return d.label;
        return key;
    }

    private Map<String, Object> parseParams() {
        Map<String, Object> params = new LinkedHashMap<>();
        String text = binding.etApiParams.getText() == null ? "" : binding.etApiParams.getText().toString().trim();
        if (text.isEmpty()) return params;
        String query = text.startsWith("?") ? text.substring(1) : text;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String k = pair.substring(0, eq).trim();
            String v = pair.substring(eq + 1).trim();
            try {
                v = java.net.URLDecoder.decode(v, "UTF-8");
            } catch (Exception ignored) { }
            params.put(k, v);
        }
        return params;
    }

    private String buildUrl() {
        String base = services().meta().currentBaseUrl();
        String qs = FinanceApiClient.buildQuery(parseParams());
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + selectedPath + (qs.isEmpty() ? "" : "?" + qs);
    }

    private String buildCurl() {
        return "curl -H \"x-api-key: <YOUR_KEY>\" \"" + buildUrl() + "\"";
    }

    private void sendRequest() {
        if (selectedPath.isEmpty()) {
            Ui.toast(this, "请先选择接口");
            return;
        }
        binding.apiProgress.setVisibility(View.VISIBLE);
        binding.tvApiResponse.setText("");
        services().meta().apiCall(selectedPath, parseParams(), state -> {
            binding.apiProgress.setVisibility(View.GONE);
            FinanceApiClient.ProxyResult res = state.data;
            if (res != null) {
                StringBuilder sb = new StringBuilder();
                sb.append("HTTP ").append(res.status);
                if (res.code != null) sb.append(" · code ").append(res.code);
                if (res.requestId != null && !res.requestId.isEmpty()) sb.append(" · request_id ").append(res.requestId);
                binding.tvApiInfo.setText(sb.toString());
                binding.tvApiResponse.setText(prettyJson(res.raw != null ? res.raw : res.data));
            } else if (state.error != null) {
                binding.tvApiInfo.setText("请求失败");
                binding.tvApiResponse.setText(state.error);
            }
        });
    }

    private static String prettyJson(com.google.gson.JsonElement el) {
        if (el == null) return "";
        try {
            com.google.gson.Gson gson = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
            return gson.toJson(el);
        } catch (Exception e) {
            return el.toString();
        }
    }
}
