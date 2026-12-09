import type { ReleaseInfo } from "@/lib/validation/releases";

export const localRelease: ReleaseInfo = {
  "version": "1.19.6",
  "tagName": "v1.19.6",
  "versionCode": 35,
  "apkName": "NowTuneUp-v1.19.6-release.apk",
  "apkSize": 13334296,
  "downloadUrl": "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.6/NowTuneUp-v1.19.6-release.apk",
  "sha256": "acfae12f897626d2eebf75fedb8251cad0cfb6232d44f4c6719df11c9ea30bb7",
  "minimumAndroid": "Android 8.0",
  "publishedAt": "2026-12-09T03:42:49Z",
  "releaseNotes": "# NowTuneUp 1.19.6 — Global gauge appearance\n\nBuild 35 supports Android 8.0 and later. The production package is `com.nowtuneup.app`, targets SDK 35, and ships as `NowTuneUp-v1.19.6-release.apk`.\n\n## Gauge appearance\n\n- Choose six built-in palettes or define a custom palette for the Analog and Digital gauges. Built-in palettes adapt to dark and daylight app themes.\n- Pick Technical, Modern, Motorsport, Classic, or Segmented numerals. Adjust number size from 80% to 140% and choose Regular, Medium, or Bold. Segmented includes DSEG7 Classic Regular and Bold and uses Regular for Medium.\n- Preview changes on sample RPM and speed gauges in Settings → Display → Gauge Appearance. Gauge settings retain the sensor, unit, alert thresholds, and integrated Shift Light.\n- Use the appearance entry in the gauge editor to reach global settings while keeping your current edits.\n\nExisting v1.19.5 dashboard imports retain both orientations, technical settings, and legacy fields. Their displayed appearance follows the app-wide settings.\n\nAutomated verification covers legacy dashboard imports, preference persistence, both gauge types and their alerts, and the v1.19.5 polling regression suite. Physical ECU, adapter, and head-unit checks remain open. [Verification report](https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/blob/v1.19.6/docs/development/v1.19.6-verification.md)\n\n\n## What's Changed\n* Publish NowTuneUp 1.19.5 signed APK on the website by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/57\n* NowTuneUp 1.19.6 global gauge appearance by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/58\n\n\n**Full Changelog**: https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/compare/v1.19.5...v1.19.6"
};

export function getLocalRelease(version?: string) {
  if (version && version !== localRelease.version) return null;
  return localRelease;
}
