import { describe, expect, it } from "vitest";
import { trustedDownloadUrl } from "@/lib/releases/trusted-download";
import { localRelease } from "@/lib/local-release";

describe("website-only downloads", () => {
  it("accepts exactly the current bundled APK URL", () => {
    expect(trustedDownloadUrl(localRelease, localRelease.version)?.href).toBe(localRelease.downloadUrl);
    expect(trustedDownloadUrl({ ...localRelease, version: "0.0.1" }, localRelease.version)).toBeNull();
  });
  it("rejects alternate hosts, paths, credentials and versions", () => {
    for (const url of ["https://nowtuneup.com.evil.test/downloads/NowTuneUp.apk",
      "https://nowtuneup.com/downloads/Other.apk", "https://nowtuneup.com/downloads/NowTuneUp.apk?version=0.0.1",
      "https://user@nowtuneup.com/downloads/NowTuneUp.apk", "http://nowtuneup.com/downloads/NowTuneUp.apk"]) {
      expect(trustedDownloadUrl({ ...localRelease, downloadUrl: url }, localRelease.version)).toBeNull();
    }
  });
  it("keeps legacy GitHub assets available", () => {
    const legacy = { ...localRelease, version: "1.19.8", downloadUrl: "https://github.com/kzabCde/NowTuneUp-Smart-OBD-Vehicle-Monitor/releases/download/v1.19.8/NowTuneUp-v1.19.8-release.apk" };
    expect(trustedDownloadUrl(legacy, localRelease.version)?.href).toBe(legacy.downloadUrl);
  });
});
