import type { ReleaseInfo } from "@/lib/validation/releases";

export const localRelease: ReleaseInfo = {
  "version": "1.19.8",
  "tagName": "v1.19.8",
  "versionCode": 37,
  "apkName": "NowTuneUp-v1.19.8-release.apk",
  "apkSize": 13399836,
  "downloadUrl": "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.8/NowTuneUp-v1.19.8-release.apk",
  "sha256": "82139a578f483bbfe5702a1db08db5c83c39848a082f22c31d993876eecfab4e",
  "minimumAndroid": "Android 8.0",
  "publishedAt": "2026-12-09T06:14:37Z",
  "releaseNotes": "# NowTuneUp 1.19.8 — Independent gauge colors and RGB picker\n\nBuild 37 · Android 8.0+ · package com.nowtuneup.app. Expected signed APK: NowTuneUp-v1.19.8-release.apk.\n\n- Set a different color scheme for each Analog or Digital gauge through Dashboard Editor → Widget Properties → Gauge Colors.\n- Choose from six gauge palettes, sixteen color swatches, or adjust Red, Green and Blue independently from 0 to 255. Compare the previous and new color, then confirm or cancel without changing the saved gauge.\n- Customize accents, numeric values, needles, active/inactive segments, scales, labels, gauge face, bezel, warning and critical colors. Existing readability/contrast and alert-state rendering safeguards remain.\n- Keep font, number size and weight shared across gauges. Dashboard canvas background remains a separate global setting with RGB selection; HUD projection stays black.\n- Per-widget colors are stored with layout JSON and retained through type conversion, duplication, and import/export. Uncustomized legacy widgets retain the previously selected global palette as a compatibility fallback; the global gauge color controls are removed. Explicit widget palettes are fixed colors. Portrait and landscape widgets are independently editable.\n- No new permissions, dependencies, Room migration, ECU polling or recording changes.\n\nAutomated verification is required before publishing. Real ECU, physical-device and display checks remain outstanding.\n\n## What's Changed\n* Publish NowTuneUp v1.19.7 verified APK on website by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/61\n* Gauge Appearance — RGB color picker instead of hex inputs by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/62\n\n\n**Full Changelog**: https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/compare/v1.19.7...v1.19.8"
};

export function getLocalRelease(version?: string) {
  if (version && version !== localRelease.version) return null;
  return localRelease;
}
