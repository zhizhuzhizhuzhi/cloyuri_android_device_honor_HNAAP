# HNAAP charging-control candidate

Status: compiled candidate only; hardware validation is required. The service is
read-only by default. `sys.charging_control.test_enabled` defaults false and is
not exposed as a user switch. Do not enable it in a release before validation.
The Settings overlay exposes the controls with a pending-verification status.

The OEM `lib_charger_interface.so` routes `chrg_enable` to
`/sys/class/hw_power/interface/enable_charger`, formatted `hidl all 0/1`.
`power_common_intf.ko` parses user/type/value. Disassembly of
`power_if_common_sysfs_set` shows **only attribute 1 (`iin_limit`) takes the
power_vote_set branch**. Attribute 0 (`enable_charger`) calls the operator
setter directly. The user field therefore does NOT provide independent vote
ownership for charging enable. The candidate uses `shell all 0/1`; the command
must not be described as an isolated charging vote or proof of physical bypass.

Only the single enable_charger node is writable. No HiZ, input_suspend,
voltage/current limits, thermal_disable, or direct-charge mode is changed.
The exact node gets a dedicated label; the vendor policy adapter includes it in
sysfs_power_202504 so OEM access is retained. Battery and USB telemetry grants
are read-only. The daemon runs as system:system, matching the verified node ownership, with a
narrow SELinux domain; it does not rely on Magisk or DAC override capabilities.

The runtime bypass request is cleared on unplug, service restart, reboot, failed
telemetry and at <=20% battery. The charging ceiling persists, defaults to 100
(disabled), and uses 5 percentage points of hysteresis. A runtime ownership flag
is written before requesting an inhibition so daemon restart can attempt release.
The flag describes our request, not exclusive ownership of this shared OEM
control. Read/write errors disable controls. No hardware write occurs during
ordinary startup with validation disabled and no outstanding request.

## Required device validation

1. Confirm real path, SELinux label, DAC, USB online and battery capacity nodes.
2. Record charging enable readback, battery status/current and USB input power.
3. With a wired adapter and sufficient battery, request a short pause, measure
   battery current under load and input power. Distinguish charge pause from a
   genuine bypass power path. A successful write alone is insufficient.
4. Disable and verify restoration; repeat unplug/replug, daemon restart, screen
   off/resume and low-battery policy. Confirm OEM charging/thermal controls still
   act and release does not override another policy's charging inhibition.
5. Check charging ceiling and hysteresis through actual health updates. The
   current monitor has no wakelock/alarm; suspend behavior is not yet proven.
6. If coexistence cannot be established, replace this shared-enable backend with
   a verified independent OEM control before enabling it in production.

Host test: c++ -std=c++17 charge_policy_test.cpp -o /tmp/charge-policy-test &&
/tmp/charge-policy-test. This covers decisions only, not hardware behavior.

## Downstream OEM control evidence

The captured OEM adsp_charge.ko routes ordinary charging enable through
`hihonor_charger_glink_enable_charge`; honor_oem_glink.ko sends property 0x101
with a four-byte enable value, without the sysfs requester identity. Direct-charge
paths dispatch separately to SC/HSC/LVC enable commands. Consequently `all` is
not evidence of a dedicated bypass mode. Firmware behavior, input power and
coexistence with other inhibitors remain device-validation requirements.
