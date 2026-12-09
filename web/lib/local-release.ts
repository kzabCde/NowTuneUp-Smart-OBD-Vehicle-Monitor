import type { ReleaseInfo } from "@/lib/validation/releases";

export const localRelease: ReleaseInfo = {
  "version": "1.19.7",
  "tagName": "v1.19.7",
  "versionCode": 36,
  "apkName": "NowTuneUp-v1.19.7-release.apk",
  "apkSize": 13383452,
  "downloadUrl": "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.7/NowTuneUp-v1.19.7-release.apk",
  "sha256": "ebf487ef1c624d706487f53cd5e468ed2cd820606fcfa59a125fe817e41211f9",
  "minimumAndroid": "Android 8.0",
  "publishedAt": "2026-12-09T05:10:43Z",
  "releaseNotes": "# NowTuneUp 1.19.7 — Dashboard simplification & driving telemetry\n\nBuild 36 · Android 8.0+ · package com.nowtuneup.app. Expected signed asset: NowTuneUp-v1.19.7-release.apk.\n\n- Global Dashboard background and gauge appearance, separate from Display/HUD. Old per-layout backgrounds remain stored; the effective theme is used by default. HUD projection remains black.\n- Stable Analog/Digital type selector and preview, preserved custom sensor name and technical configuration.\n- New gauge creation is limited to Analog and Digital; DTC is a separate utility. Existing chart widgets remain readable and may be explicitly converted.\n- Dedicated Driving Telemetry workspace: Live charts, pause inspection, actual retained time windows, recording and offline history.\n- Extended recording writes bounded chunks off the polling callback. Up to 250,000 observations, four hours, 64 MiB per session, 256 MiB total; first reached limit wins. Interrupted recording recovery retains committed chunks. Uncommitted observations can be lost on interruption or I/O failure. Newest 20 sessions retained.\n- History now contains Performance and Driving Sessions. Recorded observations are accessible in 2,000-sample pages with zoom, pan, cursor and 1/2/4x window replay. Full CSV export streams all recorded samples. Replay does not cross page boundaries automatically.\n- Legacy JSON recordings remain readable. No Room migration or new permissions.\n\nPhysical adapter/ECU, endurance and head-unit validation remain outstanding; see [verification](../development/v1.19.7-verification.md). This is a candidate until signed publication and website sync complete.\n\n\n## What's Changed\n* Publish NowTuneUp 1.19.6 signed APK on the website by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/59\n* NowTuneUp v1.19.7 — Dashboard simplification & driving telemetry (M01–M07) by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/60\n\n\n**Full Changelog**: https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/compare/v1.19.6...v1.19.7"
};

export function getLocalRelease(version?: string) {
  if (version && version !== localRelease.version) return null;
  return localRelease;
}
