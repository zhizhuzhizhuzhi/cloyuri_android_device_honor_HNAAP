# HONOR WIN (HNAAP)

Cloyuri Android 17 uses the AAP-AN00 stock 10.0.0.155 platform. Shared SM8850
CPU, runtime and scheduler settings live in `device/cloyuri/sm8850-common`.
The HD217 display, tilt-to-wake sensor, pocket mode and cooling fan are selected
by this product. Other products do not need to impersonate HNAAP.

## Inputs

Use the matching `vendor/honor/HNAAP` definitions and independently supplied
OEM files. The product needs the stock partition set in `stock-155/`, matched
vendor and ODM images in `prebuilt/`, and the proprietary modules named in
Android.bp. The HD217 runtime in `display/runtime/honor-lux.jar` includes an
OEM policy and is an external dependency. Do not mix firmware revisions or
replace checksums just to make an unverified image pass.

## Build and test

From the Android root run

```sh
python3 device/honor/HNAAP/tools/test_package_fastboot.py
bash build-cloyuri.sh --lunch cloyuri_HNAAP-cp2a-userdebug -- fastbootpackage
```

The packager validates the image digests, AVF exports and dynamic partition
budget. This target retains its matching OEM boot chain. Read the package
README before use. A passing packaging test does not verify boot or hardware.
