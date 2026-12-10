# Website-first APK publication (default)

Starting after v1.19.9, do not create a GitHub Release or tag as part of normal publication. Do not ask Actions to open or approve a PR. Existing releases and tags remain untouched.

1. Prepare Android versionName/versionCode and release notes. All four candidate workflows (Android CI, Android UI verification, Web CI, Code Quality) must pass on the exact approved head. Obtain release approval and merge into main.
2. Use **Prepare signed website APK** from reviewed main with version input, or create release/publish-vX.Y.Z from exact current main. The workflow rejects stale source, existing website branch, and non-increasing version/build.
3. Build using existing production signing credentials. Verify SHA-256, package, versionName/versionCode, non-debuggable status and signing certificate against the current production APK. No GitHub release asset or tag required. Keep raw secrets in the configured secret store.
4. Generate website metadata from the actual verified APK and release notes, including verified timestamp and direct website URL. Run website typecheck, lint, tests and build. The job creates only release/website-vX.Y.Z with the APK and metadata and prints a normal PR link. No automatic PR, no direct main push.
5. Inspect branch diff, expected version, checksum, size, CI evidence and exact source. Open normal PR, verify checks and merge with approval. If branch already exists, inspect/reuse it rather than overwrite or rebuild.
6. Confirm Vercel production READY, /api/releases/latest, /download and actual APK bytes/checksum from the website. The latest file lives at https://nowtuneup.com/downloads/NowTuneUp.apk; historical GitHub downloads are optional, not part of the current pipeline. The version query on the direct APK URL is a cache discriminator, not an archive of old versions. Metadata publishedAt records verified artifact preparation time.
7. Preserve the existing verified production download until the new PR is merged and deployed. Roll back using a known-good deployment or fix forward with a new version; never overwrite a published version.

If interrupted before a verified branch exists, diagnose the actual failing step. If branch exists, finish via manual PR. No permission expansion. Real ECU/adapter, storage endurance and clean install/upgrade checks remain outstanding until measured.

Historical release notes and assets through v1.19.9 remain in GitHub for reference. Previous automation failures were PR creation permission errors, not APK signing failures. The old tagged publication and release-asset sync workflows have been replaced.
