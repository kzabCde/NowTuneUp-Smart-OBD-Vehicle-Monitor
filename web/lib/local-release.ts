import type { ReleaseInfo } from "@/lib/validation/releases";

export const localRelease: ReleaseInfo = {
  "version": "1.19.3",
  "tagName": "v1.19.3",
  "versionCode": 32,
  "apkName": "NowTuneUp-v1.19.3-release.apk",
  "apkSize": 13186970,
  "downloadUrl": "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.3/NowTuneUp-v1.19.3-release.apk",
  "sha256": "b89509faa2c05a85f2dc0babed84f2a4396c3587c5ee365bfd8c9eeb5ef6f531",
  "minimumAndroid": "Android 8.0",
  "publishedAt": "2026-12-06T18:29:16Z",
  "releaseNotes": "# NowTuneUp 1.19.3 — Live Data Stability\n\nAndroid version **1.19.3**, build code **32**, Android 8.0 or newer.\n\n- The dashboard and Live Data screen display ECU readings as they arrive. Analog needles follow the latest reading, and expired readings clear from the live display.\n- The home screen opens without a timed splash screen and gives immediate access to Live Data while saved dashboards open.\n- OBD polling includes all requested sensors supported by the vehicle and the app. VIN reads are available on demand in Diagnostics, keeping the live polling queue available for sensor readings.\n\nUpdate frequency depends on the vehicle ECU and ELM327 adapter.\n\n\n## What's Changed\n* Release NowTuneUp 1.19.2 signed APK download on website by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/51\n* Release NowTuneUp 1.19.3 for live data stability by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/52\n\n\n**Full Changelog**: https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/compare/v1.19.2...v1.19.3"
};

export function getLocalRelease(version?: string) {
  if (version && version !== localRelease.version) return null;
  return localRelease;
}
