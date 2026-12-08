import type { ReleaseInfo } from "@/lib/validation/releases";

export const localRelease: ReleaseInfo = {
  "version": "1.19.4",
  "tagName": "v1.19.4",
  "versionCode": 33,
  "apkName": "NowTuneUp-v1.19.4-release.apk",
  "apkSize": 13219738,
  "downloadUrl": "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.4/NowTuneUp-v1.19.4-release.apk",
  "sha256": "ff4149f6806dae16ddcaaf3bc9e733565f192891fa49899711907514d26d7423",
  "minimumAndroid": "Android 8.0",
  "publishedAt": "2026-12-08T11:21:36Z",
  "releaseNotes": "# NowTuneUp 1.19.4 — Gauge and Dashboard Update\n\nAndroid version **1.19.4**, build code **33**, Android 8.0 or newer.\n\n- Analog gauges have a layered dial, a numbered scale, and colored warning zones. Digital gauges pair a large readout with a segmented scale.\n- Configure Shift Light inside either gauge style. Each gauge can use live engine RPM for its stages and redline, even when its main readout shows another sensor. Saved standalone Shift Light settings migrate into gauges.\n- Create dashboards from a template or a blank canvas, preview gauge settings before saving, and return to Live Data when leaving connection setup.\n\n\n## What's Changed\n* Publish NowTuneUp 1.19.3 signed APK on the website by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/53\n* Release NowTuneUp 1.19.4 gauges and dashboard flow by @kzabCde in https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/pull/54\n\n\n**Full Changelog**: https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/compare/v1.19.3...v1.19.4"
};

export function getLocalRelease(version?: string) {
  if (version && version !== localRelease.version) return null;
  return localRelease;
}
