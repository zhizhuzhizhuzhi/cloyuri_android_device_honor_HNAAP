# HD217 original automatic brightness

Panel identity was read from `/sys/class/graphics/fb0/lcd_model`:
`160_490 6p83 1272 x 2800 project_HD217 ver_100`.

The stock files in `stock/` are unmodified reference inputs. The default LABC
curve has19 lux/brightness knots. Original normalized-brightness mapping has2213
logical-code/panel-code knots. The panel maximum is16383. Actual temporary tests
confirmed that AOSP/HWC directly drives this raw panel range (0.1 ->1639,
0.5 ->8192), so copying the19 logical brightness values alone is incorrect.

`tools/prepare-honor-auto-brightness.py` composes both mappings, preserving every
breakpoint of both piecewise-linear stages. Coincident float32 lux coordinates
are coalesced for Android's parser. The resulting2224-point curve is placed in
`display_id_4630947066336783251.xml`, selected by the actual physical display ID.
Published stock panel nits calibration is translated into the same raw-backlight
coordinate system. The original350ms sensor period,1000ms base debounce and
minimum raw code64 are included. The previously false platform availability
flag is enabled in the framework overlay.

The HNAAP-only SimpleMappingStrategy adaptation uses linear interpolation so
that an unrelated cubic fit does not change the imported curve. The two-stage
reference was checked at1019 lux samples in Android float32 precision; maximum
error is below0.01 raw panel code. The on-device Android config parser also
validated the enabled flag and all curve points. Runtime activation and physical
sensor checks must be recorded separately; parser success alone is insufficient.

This imports the original base curve and panel mapping. OEM scene switching,
night/day policy, dual-sensor fusion and proprietary learning algorithms are
separate from this static curve port. Platform brightness adjustment remains
available.

Runtime validation (2026-12-01): actual display ID selected this DDC, automatic
brightness was active, and the TCS3720 sensor delivered valid ambient readings
at the imported350ms rate. At828.75lux, the original composite curve predicts
raw panel code6422.32; actual sysfs brightness was6422. The platform internally
renormalizes framework brightness through its brightness-to-backlight spline,
so the raw panel output is the appropriate comparison. This is a measured
operating point; a physical cover/uncover response test remains pending.
Both float brightness bounds are supplied: otherwise Android falls back to
both legacy integer bounds even when the minimum float is defined.
