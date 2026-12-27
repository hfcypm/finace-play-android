package com.finaceplay.android.feature.meta;

import android.os.Bundle;

import androidx.annotation.Nullable;

import com.finaceplay.android.core.data.MetaRepository;
import com.finaceplay.android.core.ui.FinanceActivity;
import com.finaceplay.android.core.ui.SectionView;
import com.finaceplay.android.core.ui.Ui;
import com.finaceplay.android.feature.meta.databinding.ActivityDumpBinding;

/**
 * 数据导出（对应 Web `/dump`）：日 K 全量（近 10 年）、日 K 近 10 日、复权因子三份数据包，
 * 点击「生成预签名链接」向服务端请求约 5 分钟有效的下载链接（不缓存)，可直接复制/在浏览器打开。
 */
public final class DumpActivity extends FinanceActivity {
    private ActivityDumpBinding binding;
    private SectionView secDailyK, secDailyK10d, secFactors;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDumpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupToolbar("数据导出");

        secDailyK = SectionView.of(binding.cardDumpDailyk);
        secDailyK10d = SectionView.of(binding.cardDumpDailyk10d);
        secFactors = SectionView.of(binding.cardDumpFactors);

        binding.btnDumpDailyk.setOnClickListener(v -> requestDump(
            binding.tvDailykPath.getText().toString().trim(),
            binding.tvDailykId.getText().toString().trim(),
            binding.tvDumpDailykResult, secDailyK));
        binding.btnDumpDailyk10d.setOnClickListener(v -> requestDump(
            binding.tvDailyk10dPath.getText().toString().trim(),
            binding.tvDailyk10dId.getText().toString().trim(),
            binding.tvDumpDailyk10dResult, secDailyK10d));
        binding.btnDumpFactors.setOnClickListener(v -> requestDump(
            binding.tvFactorsPath.getText().toString().trim(),
            binding.tvFactorsId.getText().toString().trim(),
            binding.tvDumpFactorsResult, secFactors));
    }

    private void requestDump(String path, String dumpId, android.widget.TextView resultView, SectionView section) {
        if (path.isEmpty()) {
            Ui.toast(this, "缺少导出接口路径");
            return;
        }
        services().meta().dumpLink(path, dumpId, state -> {
            MetaRepository.DumpLink link = state.data;
            boolean has = link != null && link.url != null && !link.url.isEmpty();
            if (has) {
                StringBuilder sb = new StringBuilder();
                sb.append("下载链接已生成");
                if (link.expiresInSeconds != null) sb.append("（有效期约 ").append(link.expiresInSeconds).append(" 秒）");
                if (!link.expiresAt.isEmpty()) sb.append("\n到期：").append(link.expiresAt);
                sb.append("\n").append(link.url);
                resultView.setText(sb.toString());
                resultView.setOnClickListener(v -> Ui.openUrl(this, link.url));
                Ui.copy(this, link.url, "下载链接");
            }
            section.update(state, has, resultView);
        });
    }
}
