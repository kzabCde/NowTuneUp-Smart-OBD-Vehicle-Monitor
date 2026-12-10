import { NextRequest, NextResponse } from "next/server";
import { getRelease } from "@/lib/github/releases";
import { localRelease } from "@/lib/local-release";
import { versionSchema } from "@/lib/validation/releases";
import { ReleaseDataError } from "@/lib/releases/normalize";
import { trustedDownloadUrl } from "@/lib/releases/trusted-download";

export async function GET(request: NextRequest) {
  const version = request.nextUrl.searchParams.get("version");
  if (!version || !versionSchema.safeParse(version).success) {
    return NextResponse.json({ error: "A valid semantic version is required" }, { status: 400 });
  }
  try {
    const release = await getRelease(version);
    const target = trustedDownloadUrl(release, localRelease.version);
    if (!target) return NextResponse.json({ error: "Release asset URL is not trusted" }, { status: 502 });
    return NextResponse.redirect(target, 307);
  } catch (error) {
    const known = error instanceof ReleaseDataError;
    return NextResponse.json({ error: known ? error.message : "Download service is unavailable" }, { status: known ? error.status : 500 });
  }
}
