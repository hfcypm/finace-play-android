package com.finaceplay.android.feature.meta;

import com.finaceplay.android.core.ui.RoutePaths;

import io.navcore.router.facade.annotation.Route;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;

import com.finaceplay.android.core.common.ApiSession;
import com.finaceplay.android.core.datastore.FinancePrefs;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.meta.databinding.ActivitySettingsBinding;

/**
 * 设置（对应 Web `/settings`）：服务器地址 + 每分钟请求数（持久化）、连接测试（实测耗时）、
 * 会话密钥（仅内存，重启失效，与 Web 一致）、主题（深色默认）、字号四档（0.9/1.0/1.1/1.2)、自选清空。
 */
@Route(path = RoutePaths.SETTINGS, name = "设置")
public final class SettingsActivity extends FinanceActivity {
    private ActivitySettingsBinding binding;
    private SectionView secConn, secServer, secKey, secPrefs, secWatchlist, secPerms;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("设置");

        secConn = SectionView.of(binding.cardConn);
        secServer = SectionView.of(binding.cardServer);
        secKey = SectionView.of(binding.cardApikey);
        secPrefs = SectionView.of(binding.cardPrefs);
        secWatchlist = SectionView.of(binding.cardWatchlistSettings);
        secPerms = SectionView.of(binding.cardPermissions);

        binding.etBaseUrl.setText(FinancePrefs.getBaseUrl(this));
        binding.etRpm.setText(String.valueOf(FinancePrefs.getRequestsPerMinute(this)));
        binding.tvCurrentBase.setText("当前生效：" + ApiSession.getBaseUrl());
        binding.tvKeyNote.setText(ApiSession.getApiKey() == null || ApiSession.getApiKey().isEmpty()
            ? "尚未设置密钥（仅存于本次运行期间，关闭应用即失效）"
            : "密钥已设置（内存中保存，关闭应用即失效）");

        String theme = FinancePrefs.getTheme(this);
        binding.chipTheme.check("light".equals(theme) ? binding.chipThemeLight.getId() : binding.chipThemeDark.getId());
        String font = FinancePrefs.getFontSize(this);
        int fontChip = "sm".equals(font) ? binding.chipFontSm.getId()
            : "lg".equals(font) ? binding.chipFontLg.getId()
            : "xl".equals(font) ? binding.chipFontXl.getId() : binding.chipFontMd.getId();
        binding.chipFontSize.check(fontChip);
        binding.tvPrefPreview.setText("预览：金融终端行情数据 · 当前字号倍率 " + FinancePrefs.fontFactor(font));

        binding.tvWatchlistCount.setText("自选股共 " + FinancePrefs.getWatchlist(this).size() + " 只");
        binding.tvPermissions.setText("受限接口（代码 2004）：资金流分时/快照/历史、筹码形态、期货 F10、高频分时/历史、"
            + "指数资金流分时、新上概念、事件搜索、成交额预测。Android 端按服务端错误原样提示，不伪造数据。");

        binding.btnSaveServer.setOnClickListener(v -> {
            String url = binding.etBaseUrl.getText() == null ? "" : binding.etBaseUrl.getText().toString().trim();
            if (url.isEmpty()) {
                Ui.toast(this, "服务器地址不能为空");
                return;
            }
            String normalized = ApiSession.normalizeBaseUrl(url);
            if (normalized == null) {
                Ui.toast(this, "地址不合法：必须为 https:// 主机（本机调试地址除外）");
                return;
            }
            String rpmText = binding.etRpm.getText() == null ? "" : binding.etRpm.getText().toString().trim();
            final int rpm;
            try {
                rpm = Integer.parseInt(rpmText);
            } catch (NumberFormatException e) {
                Ui.toast(this, "每分钟请求数必须是整数");
                return;
            }
            if (rpm < 10 || rpm > 5000) {
                Ui.toast(this, "每分钟请求数需在 10–5000 之间");
                return;
            }
            if (!normalized.equals(ApiSession.DEFAULT_BASE_URL)) {
                String host = normalized;
                try {
                    String h = new java.net.URI(normalized).getHost();
                    if (h != null) host = h;
                } catch (Exception ignored) { }
                new AlertDialog.Builder(this)
                    .setTitle("确认更改服务器地址")
                    .setMessage("目标主机「" + host + "」将接收应用发出的全部行情请求，"
                        + "其中包含内存中的 API Key。仅在你信任该地址时继续。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("仍然保存", (d, w) -> saveServerSettings(normalized, rpm))
                    .show();
                return;
            }
            saveServerSettings(normalized, rpm);
        });

        binding.btnSaveKey.setOnClickListener(v -> {
            String key = binding.etApiKey.getText() == null ? "" : binding.etApiKey.getText().toString().trim();
            ApiSession.setApiKey(key);
            binding.etApiKey.setText("");
            binding.tvKeyNote.setText(key.isEmpty() ? "已清除密钥" : "密钥已设置（内存中保存，关闭应用即失效）");
            services().invalidateAll();
            Ui.toast(this, key.isEmpty() ? "密钥已清除" : "密钥已保存到当前会话");
        });
        binding.btnClearKey.setOnClickListener(v -> {
            ApiSession.clearApiKey();
            binding.etApiKey.setText("");
            binding.tvKeyNote.setText("密钥已清除（仅存于本次运行期间）");
            services().invalidateAll();
            Ui.toast(this, "密钥已清除");
        });

        binding.btnTestConn.setOnClickListener(v -> {
            binding.tvConnState.setText("正在实测连接…");
            services().meta().testConnection(state -> {
                com.finaceplay.android.core.data.MetaRepository.ConnResult r = state.data;
                if (r != null) {
                    binding.tvConnState.setText((r.ok ? "连接成功" : "连接失败") + " · 耗时 " + r.elapsedMs + "ms"
                        + (r.message == null || r.message.isEmpty() ? "" : " · " + r.message)
                        + "\n当前地址：" + ApiSession.getBaseUrl());
                    secConn.update(state, true, binding.tvConnState);
                } else if (state.error != null) {
                    binding.tvConnState.setText(state.error);
                }
            });
        });

        binding.chipTheme.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            String value = ids.get(0) == binding.chipThemeLight.getId() ? "light" : "dark";
            FinancePrefs.setTheme(this, value);
            // P2：立即切换（AppCompatDelegate 触发栈内 Activity 重建），不再要求重启应用。
            AppCompatDelegate.setDefaultNightMode("light".equals(value)
                ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES);
        });
        binding.chipFontSize.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            String size = id == binding.chipFontSm.getId() ? "sm"
                : id == binding.chipFontLg.getId() ? "lg"
                : id == binding.chipFontXl.getId() ? "xl" : "md";
            FinancePrefs.setFontSize(this, size);
            binding.tvPrefPreview.setText("预览：金融终端行情数据 · 当前字号倍率 " + FinancePrefs.fontFactor(size));
            Ui.toast(this, "字号已保存");
            recreate();
        });

        binding.btnClearWatchlistSettings.setOnClickListener(v -> {
            FinancePrefs.clearWatchlist(this);
            binding.tvWatchlistCount.setText("自选股共 0 只");
            Ui.toast(this, "已清空自选股");
        });
    }

    /** 服务器地址 + RPM 一次保存并热生效（此前 RPM 只落盘、预算不重建）。 */
    private void saveServerSettings(String normalizedUrl, int rpm) {
        if (!FinancePrefs.setBaseUrl(this, normalizedUrl)) {
            Ui.toast(this, "服务器地址不合法，已拒绝保存");
            return;
        }
        FinancePrefs.setRequestsPerMinute(this, rpm);
        services().applyRequestsPerMinute(rpm);
        services().invalidateAll();
        binding.tvCurrentBase.setText("当前生效：" + ApiSession.getBaseUrl());
        Ui.toast(this, "服务器设置已保存");
    }
}
