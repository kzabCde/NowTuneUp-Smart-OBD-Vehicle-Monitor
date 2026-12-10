# Release process

1. Confirm `android-app` tests/lint/build and all `web` checks pass.
2. Update Android `versionName`, `versionCode`, expected output name, and the matching `docs/releases/vX.Y.Z.md` release notes together.
3. Configure repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.
4. Merge to the protected release branch, then either run **Publish Android release** manually with `1.0.0`, or create and push an annotated semantic tag:

```bash
git tag -a v1.0.0 -m "NowTuneUp 1.0.0"
git push origin v1.0.0
```

5. Watch **Publish Android release**. It tests, lints, restores the temporary key, builds/signs, renames, hashes, verifies, and publishes both files.
   The workflow rejects a release when its semantic version does not match the Android `versionName`. A manual run creates the corresponding `v1.0.0` GitHub Release and tag from the selected branch.
6. Download both assets, run `sha256sum -c NowTuneUp-v1.0.0-release.apk.sha256`, and install on a clean test device.
7. Confirm `/api/releases/latest`, `/download`, and the download redirect show the new stable release. Never mark draft or prerelease artifacts as the latest stable version.

Rollback by marking the GitHub Release unavailable, fixing forward with a new version/tag, and documenting the superseded build. Never overwrite an existing tag or signed asset.

## Verified website synchronization (1.18.0 onward)

The release workflow now rejects missing signing credentials and existing release
versions. Before publication, it verifies the APK package/version, checksum and
signing identity against the website's current production APK. Local unsigned
builds are not publishable.

After successful publication, the reusable **Sync verified Android release to
website** workflow downloads the actual stable assets, verifies their checksum,
size, signature, application ID and source version, then updates both the bundled
`NowTuneUp.apk` and `web/lib/local-release.ts`. The website's version text follows
that verified metadata. The workflow runs web checks and opens a release pull
request against `main`; it does not push directly to `main`. Merge that PR after
its required checks to deploy the website's new APK download.

Manual recovery: run the website sync workflow from the release ref with its
published version input. Existing release branches/assets are preserved. The
synchronizer refuses drafts, prereleases, mismatched signing identities,
untrusted download URLs and mismatched artifact sizes/checksums.

## v1.19.5 release gate

PR #56 must pass Android CI (debug/release unit tests, lint, debug/release build and instrumentation APK), Android UI instrumentation, web and quality checks before merge. Real USB and Bluetooth Classic validation and closed-course Time Slip comparison remain required. No tag or publish branch before approval. Retain current v1.19.4 website APK/metadata until a signed v1.19.5 release is verified.

The v1.19.4 website sync failed at `gh pr create`: GitHub Actions was not permitted to create or approve pull requests. Repository owner must check Settings > Actions > General > Workflow permissions > Allow GitHub Actions to create and approve pull requests (subject to organization policy), or manually open a PR from the verified `release/website-vX.Y.Z` branch. Do not grant broader token permissions or push directly to main. Retry now verifies the existing branch APK/metadata byte-for-byte and opens a missing PR; a mismatch fails closed. A release branch with an already merged change should not be re-published. No permission change was performed.

## v1.19.7 release gate

PR #60 must pass all Android CI, Android UI verification, Code Quality and Web CI at the exact candidate HEAD. Do not merge, tag, trigger publication, or update website metadata before explicit approval. Verify physical USB and Bluetooth Classic, long-duration recording, disconnect/reconnect, storage exhaustion, process interruption, and closed-course Time Slip; see [verification](development/v1.19.7-verification.md). Candidate version 1.19.7 / 36. Website continues serving verified v1.19.6 until signed APK, SHA-256, version and identity checks and web build succeed. If Actions cannot create the website PR, manually open the verified branch against main, validate and merge only with approval; no permission change or direct main push.

## v1.19.8 release gate

PR #62 must pass Android CI, Android UI verification, Web CI and Code Quality on the final candidate head. Release 1.19.8 / 37 through the existing immutable-tag signed workflow after merge. Preserve v1.19.7 website metadata and binary until verified signed v1.19.8 assets are synchronized and website validation passes. If Actions lacks PR creation permission, manually open the verified website branch and merge after validation; no permission changes. Confirm production deployment and download. Hardware checks remain outstanding.

## v1.19.9 release gate

PR #64 requires Android CI, Android UI verification, Web CI and Code Quality on the final candidate head. Version 1.19.9 / 38. Preserve v1.19.8 website binary and metadata until the production-signed APK and website validation pass. Use a normal manually created website PR from the verified sync branch if Actions cannot create it; do not rerun successful signing or change permissions. Confirm Vercel production and download. Real ECU/endurance checks remain outstanding.
