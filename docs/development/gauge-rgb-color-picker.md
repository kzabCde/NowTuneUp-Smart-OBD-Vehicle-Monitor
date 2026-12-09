# Gauge Appearance — RGB picker

Based on published v1.19.7 (build 36). No release or version bump in this change.

- Replace all visible Hex color inputs with a shared Compose color selection dialog. Existing six gauge palettes and canvas background presets unchanged.
- Tap any custom gauge color field (all eleven) or dashboard canvas color. Choose one of 16 swatches or adjust Red/Green/Blue from 0–255; compare original and draft swatches. Confirm commits one complete global appearance configuration. Dismiss/back/reset-draft never persists a trial color. Existing custom theme selection behavior retained.
- Restore custom gauge defaults requires confirmation, preserves canvas and typography. Existing global reset unchanged. Internal saved state and DataStore ARGB values remain compatible; no schema migration or dependencies. HUD projection remains black.
- Added two JVM tests and two Compose regression cases for preset selection, RGB, cancellation, persistence callback, reopening, and preservation of other fields. CI pending; device testing not claimed.
- No polling, ECU, recording, gauge geometry or website changes. Keep Draft PR until verification and approval.
