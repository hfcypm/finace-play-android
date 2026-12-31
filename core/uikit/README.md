# Core UI Kit

A domain-neutral Android View toolkit. It deliberately accepts already-formatted strings, primitive chart values, colors and callbacks from the host.

## Components

- UiRow / UiRowAdapter: two-column list rows with host-defined tone colors and payloads.
- LineChartView: multi-series time/value chart.
- CandleChartView: OHLCV chart and selection callback.
- SparklineView: compact value trend.
- DonutChartView: weighted segments with caller-provided colors.

No finance models, market calendars, endpoint catalogs, product formatters, global theme, navigation or DI are included. The host owns data mapping, number/date formatting, accessibility language, palette and interaction semantics.

```groovy
implementation("io.github.hfcypm.finaceplay:core-uikit:<version>")
```

## Minimal list use

```java
UiRowAdapter adapter = new UiRowAdapter();
adapter.setToneColors(positiveColor, negativeColor, neutralColor, accentColor);
adapter.setOnRowClickListener((row, position) -> openHostDetail(row.id));
adapter.submitRows(Collections.singletonList(new UiRow(
    "stable-id", "Title", "Subtitle", "Value", "Description",
    UiRow.Tone.NEUTRAL, null)));
recyclerView.setAdapter(adapter);
```

## Contract

- Threading: create and update Android Views/adapter on the main thread. ListAdapter performs diff work according to AndroidX implementation.
- Lifecycle: host owns the View, RecyclerView, adapter, and event listener. Clear references when the adapter outlives the view.
- Errors: the module does not format domain errors or numbers; host maps domain values to display strings and handles click failures.
- Identity: supply stable unique UiRow ids for reliable diffing. Without ids, title/subtitle are used as fallback identity.
- Accessibility: host supplies meaningful content descriptions and validates contrast, text scaling, and touch targets in its theme.
- Rendering: chart data volume and refresh cadence are host responsibilities.

## Dependencies and shrinking

Android library exposing RecyclerView in its public API. No reflection-based entry points or consumer keep rules are required. Include UI regression coverage in the consuming app.

This is an initial reusable View toolkit, not a Compose library. Existing product UI classes remain unchanged as compatibility implementations until each call site migrates and behavior parity is verified.
