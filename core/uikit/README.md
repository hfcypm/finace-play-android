# Core UI Kit

A domain-neutral Android View toolkit. It deliberately accepts already-formatted strings, primitive chart values, colors and callbacks from the host.

## Components

- `UiRow` / `UiRowAdapter`: two-column list rows with host-defined tone colors and payloads.
- `LineChartView`: multi-series time/value chart.
- `CandleChartView`: OHLCV chart and selection callback.
- `SparklineView`: compact value trend.
- `DonutChartView`: weighted segments with caller-provided colors.

No finance models, market calendars, endpoint catalogs, product formatters, global theme, navigation or DI are included. The host owns data mapping, number/date formatting, accessibility language, palette and interaction semantics.

```groovy
implementation("io.github.hfcypm.finaceplay:core-uikit:0.1.0")
```

This is an initial reusable View toolkit, not a Compose library. Existing product UI classes remain unchanged as compatibility implementations until each call site migrates and behavior parity is verified.
