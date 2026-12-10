# NowTuneUp (NTU)

NowTuneUp v1.19.5 introduced [polling optimization](docs/development/v1.19.5-polling-optimization.md). Version 1.19.6 adds [global gauge appearance](docs/development/v1.19.6-global-gauge-appearance.md). Version 1.19.7 adds [dashboard simplification and driving telemetry](docs/development/v1.19.7-dashboard-telemetry-refactor.md). Version 1.19.8 adds [independent gauge colors and RGB selection](docs/development/gauge-rgb-color-picker.md). Version 1.19.9 adds [recording-only telemetry and millisecond inspection](docs/development/recording-only-telemetry.md). [Release notes](docs/releases/v1.19.9.md). Website downloads use the verified bundled APK.

NowTuneUp is a local-first Android vehicle monitor and its official Next.js product/release website. The Android app reads standardized, read-only OBD-II data through ELM327-compatible USB OTG and Bluetooth Classic adapters. The website explains compatibility and installation, serves the verified production APK directly; historical GitHub assets remain optional.

## Monorepo

```text
android-app/             Kotlin/Compose Android application
web/                     Next.js App Router website
.github/workflows/       Android, web, quality and signed website APK CI
scripts/                 Release naming/checksum verification
docs/                    Architecture, security, release and hardware plans
```

## System architecture

```text
Vehicle ECU → ELM327 → USB OTG → Android transport → command queue
    → OBD session/repository → ViewModel/StateFlow → Compose UI
                                      ↓
                               Room + DataStore

Approved main → signed APK + SHA-256 → verified website branch
    → normal reviewed PR → Vercel → official website APK
```

No standalone backend exists. The verified bundled APK is the production artifact; historical GitHub lookup is optional.

## Android application

- Package: `com.nowtuneup.app`; Android 8.0/API 26 minimum; target/compile SDK 35; version defined in `android-app/app/build.gradle.kts`.
- Compose Material 3 automotive dashboard, portrait/landscape layout, live-data search, read-only DTC scan, local trips, settings, CSV writer, Room and DataStore.
- Settings → Display → Gauge Appearance sets the palette and number style for Analog and Digital gauges. The page previews changes offline and keeps saved dashboard layouts and technical settings intact.
- `ObdTransport` abstraction with debug mock and usb-serial-for-android implementation.
- Serialized, timeout-bounded commands; sequential `ATZ`, `ATE0`, `ATL0`, `ATS0`, `ATH0`, `ATSP0`; Mode 01 PID parsing and read-only Mode 03.
- There is no internet permission. The normal monitoring and diagnostic UI is read-only; legacy internal DTC clear code is not a supported user-facing feature.

Hardware requires Android USB Host/OTG, an ELM327-compatible USB adapter, and an OBD-II vehicle. The serial library supports common CDC ACM, FTDI, CP210x, CH340/CH341, and PL2303 devices. Adapter and vehicle behavior still requires physical testing.

The text-based Gradle launcher downloads the pinned Gradle 8.14.4 distribution to the user Gradle cache on first use.

```bash
cd android-app
./gradlew clean
./gradlew test
./gradlew lint
./gradlew assembleDebug
```

Debug output is `android-app/app/build/outputs/apk/debug/NowTuneUp-v1.19.9-ui-test.apk`.
The candidate release build is `android-app/app/build/outputs/apk/release/NowTuneUp-v1.19.9-release.apk`. Production signing uses the existing release workflow.

Mock OBD is not enabled by default. BLE remains an experimental, disabled transport. Standard polling uses equal round-robin for demanded supported PIDs; active Time Slip uses speed priority and OBD-only timing. See the development guide for limits and validation.

## Website

The mobile-first dark website includes `/`, `/download`, `/releases`, `/releases/[version]`, `/features`, `/install-guide`, `/supported-devices`, `/privacy`, and `/terms`. Server Components render content; server-only GitHub helpers validate all external data with Zod. APIs:

- `GET /api/releases/latest` returns normalized stable-release metadata.
- `GET /api/downloads?version=1.0.0` validates the semantic version and redirects to the current verified website APK or a legacy GitHub asset.

```bash
cd web
cp .env.example .env.local
npm ci
npm run typecheck
npm run lint
npm run test
npm run build
```

Vercel can import the repository root directly: the root workspace manifest exposes one pinned Next.js/React runtime and delegates builds to `web`, while the root `vercel.json` selects `web/.next`. Alternatively, set the Vercel Root Directory to `web`. Configure:

| Variable | Required | Exposure |
|---|---:|---|
| `GITHUB_REPOSITORY_OWNER` | Yes | Server only |
| `GITHUB_REPOSITORY_NAME` | Yes | Server only |
| `GITHUB_TOKEN` | No, recommended for rate limits | Server only |
| `NEXT_PUBLIC_SITE_URL` | Yes | Public canonical site URL |

The website never bundles `GITHUB_TOKEN`; public repositories work anonymously.

## Signing and releases

GitHub Actions uses encrypted secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. Never commit a keystore or credentials. Run **Prepare signed website APK** after final CI and approval, on reviewed main or a matching release/publish-vX.Y.Z branch. It builds and validates the signed artifact, pushes release/website-vX.Y.Z, and prints a manual PR link. No GitHub Release, tag or automatic PR is created.

Artifacts are `NowTuneUp-v1.0.0-release.apk` and `NowTuneUp-v1.0.0-release.apk.sha256`. See [release process](docs/release-process.md).

## Safety, privacy, and security

Vehicle data remains on-device unless the user explicitly exports a CSV. NowTuneUp is informational and read-only: it does not flash, code, clear codes, or modify vehicle systems. Park safely before using it; a PID or DTC is not a mechanical diagnosis. The website bundles the last verified stable APK in `web/public/downloads/NowTuneUp.apk`; the verified bundled APK and matching metadata are the source of truth. The candidate never changes public download facts before publication and verified synchronization.

## Known limitations

- Physical USB permission/detach behavior, baud negotiation, ECU compatibility, and long-running monitoring require a real-device test matrix.
- Generic DTC descriptions can differ from manufacturer service information.
- GitHub’s anonymous API has lower rate limits; configure the server-only token for production.
- Production APK preparation requires owner-provided signing secrets.

## Troubleshooting

- **No USB device:** verify USB Host/OTG, cable, adapter power, and chipset support.
- **Permission denied:** reconnect and approve Android’s USB dialog.
- **ELM327 unavailable/`NO DATA`:** turn ignition on and verify protocol/PID support; missing data is never zero.
- **Website release unavailable:** check the bundled APK, matching metadata, production deployment and checksum; GitHub is not required for current downloads.
