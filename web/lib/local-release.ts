import type { ReleaseInfo } from "@/lib/validation/releases";

export const localRelease: ReleaseInfo = {
  "version": "1.19.5",
  "tagName": "v1.19.5",
  "versionCode": 34,
  "apkName": "NowTuneUp-v1.19.5-release.apk",
  "apkSize": 13252506,
  "downloadUrl": "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.5/NowTuneUp-v1.19.5-release.apk",
  "sha256": "2d053a47b25085037114c0ca6dec406de39c055ac02b98fa3d65fd4606a191b2",
  "minimumAndroid": "Android 8.0",
  "publishedAt": "2026-12-08T16:46:51Z",
  "releaseNotes": "# NowTuneUp 1.19.5 — Polling Engine Optimization\n\nAndroid version **1.19.5**, build code **34**, Android 8.0 or newer.\n\nRelease candidate — not published until review, CI and hardware gates are satisfied.\n\n- Equal round-robin for all requested supported physical PIDs. Dashboard and HUD request visible gauges and dependencies; Live Data requests all mutually supported values.\n- Faster prompt-complete commands on proven healthy adapters, with conservative pacing for startup, poor health and failures.\n- Adaptive per-PID freshness, real source timestamps and conservative boost dependencies; no invented values.\n- Independent gauge subscriptions, direct recording and min/max, bounded chart updates.\n- Source-owned OBD-only Time Slip with protected speed-priority scheduling and cancellation on missing speed. Distance remains estimated from OBD speed, not certified track timing.\n- Measured polling statistics in Garage and Live Data, including per-PID Hz, latency and timeout counts.\n\nEqual polling favors fairness: RPM/speed may update more slowly in a large normal dashboard than in the previous weighted scheduler. Actual rates depend on the ECU and transport. BLE is not a production transport. No database migration or new dependency is required. See [development notes](../development/v1.19.5-polling-optimization.md) and [benchmark and release gates](../development/v1.19.5-verification.md).\n\n\n## What's Changed\n* Publish NowTuneUp 1.19.4 signed APK on the website by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/55\n* NowTuneUp v1.19.5 — Polling Engine Optimization (M01–M08) by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/56\n\n\n**Full Changelog**: https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/compare/v1.19.4...v1.19.5"
};

export function getLocalRelease(version?: string) {
  if (version && version !== localRelease.version) return null;
  return localRelease;
}
