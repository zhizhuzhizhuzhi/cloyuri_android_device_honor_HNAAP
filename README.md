# Cloyuri OS for HONOR WIN (HNAAP)

Device tree for the HONOR WIN (AAP-AN00), targeting Android 17 and OEM 10.0.0.155 vendor firmware.
The product is `cloyuri_HNAAP-cp2a-userdebug`.

Sync using the `honor` manifest group. Building this device requires matching OEM inputs in
`vendor/honor/HNAAP`, as referenced by the board and product makefiles, and the Cloyuri GApps
prerequisites. The OEM images, proprietary libraries and OEM reference material are external
dependencies. This repository contains device configuration, overlays and adaptation source.

The device's bring-up targets are the system, system_ext and product images. Keep the matched
OEM boot chain. A source checkout by itself does not reproduce the full flashable product.
