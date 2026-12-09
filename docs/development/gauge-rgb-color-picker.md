# Gauge Appearance — RGB picker

Based on published v1.19.7 (build 36). No release or version bump in this change.

- Replace all visible Hex color inputs with a shared Compose color selection dialog. Existing six gauge palettes and canvas background presets unchanged.
- Tap any custom gauge color field (all eleven) or dashboard canvas color. Choose one of 16 swatches or adjust Red/Green/Blue from 0–255; compare original and draft swatches. Confirm commits one complete global appearance configuration. Dismiss/back/reset-draft never persists a trial color. Existing custom theme selection behavior retained.
- Restore custom gauge defaults requires confirmation, preserves canvas and typography. Existing global reset unchanged. Internal saved state and DataStore ARGB values remain compatible; no schema migration or dependencies. HUD projection remains black.
- Added two JVM tests and two Compose regression cases for preset selection, RGB, cancellation, persistence callback, reopening, and preservation of other fields. CI pending; device testing not claimed.
- No polling, ECU, recording, gauge geometry or website changes. Keep Draft PR until verification and approval.

## Scope revision — per-widget colors

User requested independent colors for every gauge, with shared font/size/weight retained. Remove global gauge-color palette and custom controls. Global canvas background remains separate and editable; legacy global palette/custom values are preserved, hidden and used only as fallback for widgets without explicit colors, so old profiles do not change on upgrade. Global reset never modifies that fallback. Each widget stores an optional complete opaque GaugeColorScheme in its JSON configuration, validated at codec boundary, copied with widget, preserved on conversion and isolated by orientation. Per-widget palette presets and all 11 RGB fields edit the local draft; apply and dashboard save commit, cancel discards. Restore affects one gauge. Explicit palettes are fixed colors, not theme-adaptive. Legacy fields are retained. No Room schema change or dependency. Existing global preview uses legacy sample colors; font/size still affect every gauge. CI required on new HEAD.

## Release preparation

User approved publication of the next APK and website update. Candidate version 1.19.8 / 37. All four workflows must pass on the final PR head before merge. Existing release signing and website sync remain unchanged. Device checks remain outstanding.
