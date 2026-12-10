import type { ReleaseInfo } from "@/lib/validation/releases";

/** Only the current verified version can use the mutable bundled APK path. */
export function trustedDownloadUrl(release: ReleaseInfo, currentVersion: string): URL | null {
  let target: URL;
  try { target = new URL(release.downloadUrl); } catch { return null; }
  if (target.protocol !== "https:" || target.username || target.password || target.port || target.hash) return null;
  const website = "https://nowtuneup.com/downloads/NowTuneUp.apk?version=" + encodeURIComponent(currentVersion);
  if (release.version === currentVersion && target.href === website) return target;
  if (target.hostname === "github.com") return target; // Legacy published releases.
  return null;
}
