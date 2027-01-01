package io.finaceplay.benchmarks;

import com.finaceplay.android.core.config.FrameworkConfig;
import com.finaceplay.android.core.kernel.state.DataState;
import com.finaceplay.android.core.network.core.NetworkRequest;
import com.finaceplay.android.core.store.DataStore;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode({Mode.Throughput, Mode.AverageTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class FrameworkHotPathBenchmark {
    private DataStore<String, String, String> store;

    @Setup(Level.Trial)
    public void setUp() {
        store = new DataStore<>(
                Runnable::run,
                Runnable::run,
                DataStore.TimeSource.system(),
                64,
                failure -> "failure",
                DataStore.Diagnostics.noop());
        store.load("profile", "fallback", 60_000L, () -> "cached", false, ignored -> { });
    }

    @Benchmark
    public FrameworkConfig buildFrameworkConfig() {
        return FrameworkConfig.builder()
                .debug(true)
                .logger((level, tag, message, error) -> { })
                .timeSource(System::currentTimeMillis)
                .build();
    }

    @Benchmark
    public DataState<String, String> createSuccessState() {
        return DataState.success("ready", System.currentTimeMillis());
    }

    @Benchmark
    public NetworkRequest buildRequestSnapshot() {
        return NetworkRequest.builder("GET", "https://example.invalid/resource")
                .header("Accept", "application/json")
                .timeoutMillis(5_000L)
                .build();
    }

    @Benchmark
    public void freshDataStoreCacheHit(Blackhole blackhole) {
        store.load("profile", "fallback", 60_000L, () -> "unused", false, blackhole::consume);
    }
}
