# Recording-only driving telemetry

Base v1.19.8. User requested graphs only for explicitly started and stopped recording, continuous capture when returning to gauges, one graph per signal.

- Remove live graph tabs, rolling 1200-sample buffer and 100 ms snapshot publisher. Idle source responses are not retained for charts. Live Data continues to show current values only. Telemetry page no longer asks for all PIDs when idle; active recording still requests all supported PIDs independent of route. Existing Time Slip priority preserved.
- Single canonical Driving Telemetry workspace: Start / Stop & Save, Return to Dashboard while recording, history after stop. History Driving Sessions links here instead of duplicating the graph panel. Normal app chrome shows REC shortcut; immersive HUD remains clean. Application-scoped recording repository remains independent of Compose navigation.
- Chunk writes during active capture are temporary durable recording data, not published history. Explicit stop finalizes. Existing resource limits, partial recovery and interruption safeguards retained, with reasons; a session with zero samples is not saved. No recording auto-start.
- Saved session detail scans finalized files twice on IO for a bounded overview, one PID per graph with common elapsed-time axis. All signals shown once. 256 time buckets per signal retain measured first/last/min/max points and discontinuity segment IDs (up to 1024 points). Actual stats use all valid measurements. Invalid/disconnected observations and gaps >1.5 seconds break curves; no synthetic values. Full CSV and original chunks unchanged, including legacy JSON. Old page reader retained for compatibility/tests, removed from UI. No zoom/replay/pagination or live graph duplicates. Overview is not a raw point-by-point export. Physical ECU, endurance and head-unit tests remain pending.
- Tests: 3 JVM overview cases, persistence before/after start/stop and reopened overview, navigation checks. CI pending. No release, version, database or website changes.

## Millisecond precision
- Shared session-relative x-axis in milliseconds (three fractional decimals; underlying monotonic nanoseconds unchanged). Select All, 10,000, 1,000, 100, 10 or 1 ms, enter elapsed millisecond start and apply or step previous/next. Scan only finalized indexed sessions on IO; no live chart. Single chart per signal remains, including signals with no values in selected window.
- Exact measured points retained up to 1,024 per signal, otherwise bounded extrema-preserving overview. Zoom narrows the window to inspect actual raw samples. Tap graph to inspect nearest displayed measured point with its actual timestamp and value, not an interpolated cursor value. All raw records and CSV unchanged. Sampling frequency still depends on ECU/adapter/PID polling; milliseconds are a time coordinate, not a 1 kHz acquisition claim.
- Two additional JVM tests and persisted window instrumentation assertion. CI required again on new head.

## Release preparation

User approved publication of the next APK and website update. Candidate version 1.19.9 / 38. All four automated workflows passed on implementation commit 30343a9; repeat checks on the final versioned candidate before merge. No hardware results claimed. Use the existing verified signed APK pipeline, then open the verified website branch manually if automatic PR creation is denied. Do not rerun a successful signed release or replace its assets.
