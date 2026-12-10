import type { ReleaseInfo } from "@/lib/validation/releases";

export const localRelease: ReleaseInfo = {
  "version": "1.19.9",
  "tagName": "v1.19.9",
  "versionCode": 38,
  "apkName": "NowTuneUp-v1.19.9-release.apk",
  "apkSize": 13399836,
  "downloadUrl": "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.9/NowTuneUp-v1.19.9-release.apk",
  "sha256": "bf05c3796c6d16ab74229a660167adb35f864744b5b5b43fb629ad26f24870b3",
  "minimumAndroid": "Android 8.0",
  "publishedAt": "2026-12-10T06:00:05Z",
  "releaseNotes": "# NowTuneUp 1.19.9 — Recording-only driving telemetry\n\nBuild 38 · Android 8.0+ · package com.nowtuneup.app. Expected signed APK: NowTuneUp-v1.19.9-release.apk.\n\n- Start recording explicitly, return to the dashboard while capture continues, then stop and save. The normal app bar shows a recording shortcut.\n- Remove continuously collected live graph snapshots and duplicated live/history graph interfaces. Driving Telemetry is the single saved-session workspace; Live Data still shows current readings and performance history remains independent.\n- View one graph per recorded PID, with its own value scale and shared session-relative time axis. Source observations, invalid samples and disconnect gaps are retained; no fabricated readings.\n- Inspect recorded timestamps in milliseconds with three fractional digits. View the full session or select 10,000 / 1,000 / 100 / 10 / 1 ms windows; enter an elapsed start time, step windows, and tap a graph to inspect an actual displayed sample.\n- Retain every measured point in windows containing up to 1,024 valid points per signal. Larger windows use a bounded measured-extrema overview. The raw recording and full CSV remain unchanged. Millisecond coordinates do not imply 1 kHz ECU sampling.\n- Existing recording limits, interrupted-session recovery and prior recordings remain supported. No new permissions or Room migration.\n\nAutomated verification is required on the final release candidate. Real adapter, ECU and long-duration hardware checks remain outstanding.\n\n\n## What's Changed\n* Publish NowTuneUp v1.19.8 verified APK on website by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/63\n* Driving Telemetry — recording only, one graph per signal by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/64\n\n\n**Full Changelog**: https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/compare/v1.19.8...v1.19.9"
};

export function getLocalRelease(version?: string) {
  if (version && version !== localRelease.version) return null;
  return localRelease;
}
