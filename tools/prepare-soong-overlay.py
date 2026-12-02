#!/usr/bin/env python3
"""Keep HONOR custom super partitions on Make's supported packaging path."""
from pathlib import Path
import difflib
import sys
source = Path(sys.argv[1]) / 'build/soong/fsgen/filesystem_creator.go'
out = Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
original = source.read_text()
start = '\tif buildingSuperImage(partitionVars) {'
end = '\n\tctx.Config().Get(fsGenStateOnceKey)'
assert original.count(start) == 1
before, tail = original.split(start, 1)
block, after = tail.split(end, 1)
replacement = ('\t// HONOR custom dynamic partitions are packaged by Make, not fsgen.\n'
               '\tif ctx.Config().DeviceProduct() != "cloyuri_HNAAP" {\n'
               + '\n'.join('\t' + line if line else line for line in (start + block).split('\n'))
               + '\n\t}\n')
patched = before + replacement + end + after
assert patched.count('else if partitionVars.ProductUseDynamicPartitions {') == 2
patched = patched.replace('else if partitionVars.ProductUseDynamicPartitions {', 'else if partitionVars.ProductUseDynamicPartitions && ctx.Config().DeviceProduct() != "cloyuri_HNAAP" {')
destination = out / source.name
if not destination.exists() or destination.read_text() != patched:
    destination.write_text(patched)
(out / 'honor-custom-super.patch').write_text(''.join(difflib.unified_diff(original.splitlines(True), patched.splitlines(True), fromfile='a/build/soong/fsgen/filesystem_creator.go', tofile='b/build/soong/fsgen/filesystem_creator.go')))
print('Prepared HONOR-only Make super packaging overlay')

# Stock vendor ships power AIDL V6. Link the QTI server's V7 stubs statically
# so the replacement does not require an absent vendor V7 shared library.
power_source = Path(sys.argv[1]) / 'vendor/qcom/opensource/power/Android.bp'
power_original = power_source.read_text()
assert power_original.count('"android.hardware.power-ndk_shared"') >= 1
power_patched = power_original.replace('"android.hardware.power-ndk_shared"',
                                       '"android.hardware.power-ndk_static"', 1)
# HNAAP vendor libc++ predates the compiler's std::__1::__hash_memory symbol.
# Keep this leaf service's C++ runtime self-contained instead of replacing vendor libc++.
power_patched = power_patched.replace(
    'name: "android.hardware.power-service-qti",',
    'name: "android.hardware.power-service-qti",\n    stl: "c++_static",', 1)
power_destination = out / 'power.Android.bp'
if not power_destination.exists() or power_destination.read_text() != power_patched:
    power_destination.write_text(power_patched)
(out / 'honor-qti-power-static-aidl.patch').write_text(''.join(difflib.unified_diff(
    power_original.splitlines(True), power_patched.splitlines(True),
    fromfile='a/vendor/qcom/opensource/power/Android.bp',
    tofile='b/vendor/qcom/opensource/power/Android.bp')))

# Exercise real linker relocation/constructors without registering a second HAL.
power_main = Path(sys.argv[1]) / 'vendor/qcom/opensource/power/main.cpp'
power_main_original = power_main.read_text()
assert power_main_original.count('int main() {') == 1
power_main_patched = power_main_original.replace(
    '#include "Power.h"', '#include "Power.h"\n#include <cstdio>\n#include <cstring>', 1).replace(
    'int main() {',
    'int main(int argc, char** argv) {\n'
    '    if (argc == 2 && std::strcmp(argv[1], "--check-runtime") == 0) {\n'
    '        std::puts("HONOR_QTI_POWER_RUNTIME_OK");\n'
    '        return 0;\n'
    '    }', 1)
power_main_destination = out / 'power.main.cpp'
if not power_main_destination.exists() or power_main_destination.read_text() != power_main_patched:
    power_main_destination.write_text(power_main_patched)

# The original HNAAP 155 crosvm accepts --irqchip=kernel but predates the
# allow-vgic-its suboption. Keep this adaptation isolated to this build runner.
avf_source = Path(sys.argv[1]) / 'packages/modules/Virtualization/android/virtmgr/src/crosvm.rs'
avf_original = avf_source.read_text()
avf_old = '        let allow_vgic_its = !context.config.protectedVm || context.config.allowVgicItsInPvm;\n        self.arg(format!("--irqchip=kernel[allow-vgic-its={allow_vgic_its}]"));'
avf_new = '        // HNAAP stock 155 VMM uses the pre-suboption irqchip CLI.\n        self.arg("--irqchip=kernel");'
assert avf_original.count(avf_old) == 1, 'AVF irqchip source changed; review compatibility overlay'
avf_patched = avf_original.replace(avf_old, avf_new)
avf_patched = avf_patched.replace("fn add_aarch64_specific_args(&mut self, context: &RunContext)", "fn add_aarch64_specific_args(&mut self, _context: &RunContext)")
avf_destination = out / 'crosvm.rs'
if not avf_destination.exists() or avf_destination.read_text() != avf_patched:
    avf_destination.write_text(avf_patched)
(out / 'honor-stock-vmm-cli.patch').write_text(''.join(difflib.unified_diff(avf_original.splitlines(True), avf_patched.splitlines(True), fromfile='a/packages/modules/Virtualization/android/virtmgr/src/crosvm.rs', tofile='b/packages/modules/Virtualization/android/virtmgr/src/crosvm.rs')))

# Keep private AVF dependencies inside the Virtualization module boundary.
bp_source = Path(sys.argv[1]) / 'packages/modules/Virtualization/android/virtmgr/Android.bp'
bp_extra = Path(sys.argv[1]) / 'vendor/honor/HNAAP/virtualization-prebuilts.bp.inc'
bp_patched = bp_source.read_text() + '\n' + bp_extra.read_text()
bp_dest = out / 'virtmgr.Android.bp'
if not bp_dest.exists() or bp_dest.read_text() != bp_patched:
    bp_dest.write_text(bp_patched)

# Stock HNAAP AIDL reports REAR plus an empty location. MagicOS supplies its own
# UDFPS handling; AOSP needs an explicit ultrasonic type and native geometry.
fp_source = Path(sys.argv[1]) / 'frameworks/base/services/core/java/com/android/server/biometrics/sensors/fingerprint/aidl/Sensor.java'
fp_original = fp_source.read_text()
fp_anchor = '        final List<ComponentInfoInternal> componentInfo = new ArrayList<>();'
assert fp_original.count(fp_anchor) == 1, 'Review HNAAP fingerprint mapping against updated Sensor.java'
fp_fix = '''        // HNAAP-only stock HAL compatibility; no changes to strength or authentication.
        if ("HNAAP".equals(android.os.SystemProperties.get("ro.product.device"))
                && prop.commonProps.sensorId == 0
                && prop.sensorType == android.hardware.biometrics.fingerprint.FingerprintSensorType.REAR
                && prop.sensorLocations != null && prop.sensorLocations.length == 1
                && prop.sensorLocations[0].sensorRadius == 0) {
            prop.sensorType = android.hardware.biometrics.fingerprint.FingerprintSensorType.UNDER_DISPLAY_ULTRASONIC;
            // DT bounds in thousandths: (444,734)-(556,785), panel 1272x2800.
            // Native radius from DT is 71 px. Confirm alignment during enrollment.
            prop.sensorLocations[0].sensorLocationX = 636;
            prop.sensorLocations[0].sensorLocationY = 2127;
            prop.sensorLocations[0].sensorRadius = 71;
            Slog.i(TAG, "Applied HNAAP ultrasonic fingerprint geometry");
        }
'''
fp_patched = fp_original.replace(fp_anchor, fp_fix + fp_anchor)
fp_destination = out / 'Sensor.java'
if not fp_destination.exists() or fp_destination.read_text() != fp_patched:
    fp_destination.write_text(fp_patched)
(out / 'honor-udfps-sensor.patch').write_text(''.join(difflib.unified_diff(fp_original.splitlines(True), fp_patched.splitlines(True), fromfile='a/frameworks/base/services/core/java/com/android/server/biometrics/sensors/fingerprint/aidl/Sensor.java', tofile='b/frameworks/base/services/core/java/com/android/server/biometrics/sensors/fingerprint/aidl/Sensor.java')))

# HONOR's legacy scalar sensor events may use the generic float-array arm.
# Normalize that known representation before the strict AIDL union accessor.
sensor_convert = Path(sys.argv[1]) / 'hardware/interfaces/sensors/aidl/convert/convert.cpp'
convert_original = sensor_convert.read_text()
convert_anchor = '            dst->data[0] = src.payload.get<Event::EventPayload::scalar>();'
assert convert_original.count(convert_anchor) == 1
convert_fixed = '''            if (src.payload.getTag() == Event::EventPayload::Tag::data) {
                static bool logged = false;
                if (!logged) {
                    LOG(WARNING) << "HNAAP scalar sensor using data payload: type="
                                 << static_cast<int32_t>(src.sensorType)
                                 << " handle=" << src.sensorHandle;
                    logged = true;
                }
                dst->data[0] = src.payload.get<Event::EventPayload::data>().values[0];
            } else {
                dst->data[0] = src.payload.get<Event::EventPayload::scalar>();
            }'''
convert_patched = convert_original.replace(convert_anchor, convert_fixed)

convert_destination = out / 'sensor-convert.cpp'
if not convert_destination.exists() or convert_destination.read_text() != convert_patched:
    convert_destination.write_text(convert_patched)
(out / 'honor-sensor-scalar.patch').write_text(''.join(difflib.unified_diff(convert_original.splitlines(True), convert_patched.splitlines(True), fromfile='a/hardware/interfaces/sensors/aidl/convert/convert.cpp', tofile='b/hardware/interfaces/sensors/aidl/convert/convert.cpp')))

# Load HONOR's package-0x02 resources only for the original camera APK.
resources_source = Path(sys.argv[1]) / 'frameworks/base/core/java/android/app/ResourcesManager.java'
resources_original = resources_source.read_text()
resources_anchor = '        final AssetManager.Builder builder = new AssetManager.Builder().setNoInit();'
assert resources_original.count(resources_anchor) == 1
resources_extra = '''        if ("HNAAP".equals(android.os.Build.DEVICE) && key.mResDir != null
                && (key.mResDir.contains("/HonorCamera/")
                    || key.mResDir.contains("/com.hihonor.camera-"))) {
            try {
                builder.addApkAssets(ApkAssets.loadFromPath(
                        "/system_ext/etc/honor-camera/honor-framework-res.apk"));
            } catch (IOException e) {
                Log.e(TAG, "HONOR camera extension resources unavailable", e);
            }
        }
'''
resources_patched = resources_original.replace(resources_anchor,resources_anchor+"\n"+resources_extra)
resources_destination = out / 'ResourcesManager.java'
if not resources_destination.exists() or resources_destination.read_text()!=resources_patched:
    resources_destination.write_text(resources_patched)
(out/'honor-camera-resources.patch').write_text(''.join(difflib.unified_diff(resources_original.splitlines(True),resources_patched.splitlines(True),fromfile='a/frameworks/base/core/java/android/app/ResourcesManager.java',tofile='b/frameworks/base/core/java/android/app/ResourcesManager.java')))

# These closed Qualcomm libraries target the stock 4 KiB kernel on HNAAP.
perf_source = Path(sys.argv[1]) / 'vendor/qcom/common/system/perf/Android.bp'
perf_original = perf_source.read_text()
perf_patched = perf_original
for module in ['vendor.qti.hardware.perf2-V1-ndk', 'vendor.qti.hardware.iop@2.0', 'libqti_performance', 'perfservice', 'libqti-perfd-client_system']:
    anchor = '    name: "' + module + '",'
    assert perf_patched.count(anchor) == 1
    perf_patched = perf_patched.replace(anchor, anchor + '\n    ignore_max_page_size: true,')
perf_destination = out / 'perf.Android.bp'
if not perf_destination.exists() or perf_destination.read_text() != perf_patched:
    perf_destination.write_text(perf_patched)

# HONOR camera animations encode Bezier points as the standard delta attributes.
anim_source = Path(sys.argv[1]) / 'frameworks/base/core/java/android/view/animation/AnimationUtils.java'
anim_original = anim_source.read_text()
anim_anchor = '            } else if (name.equals("pathInterpolator")) {'
assert anim_original.count(anim_anchor) == 1
anim_branch = '''            } else if ("HNAAP".equals(android.os.Build.DEVICE)
                    && name.equals("cubicBezierInterpolator")) {
                final String ns = "http://schemas.android.com/apk/res/android";
                interpolator = new PathInterpolator(
                        attrs.getAttributeFloatValue(ns, "fromXDelta", 0f),
                        attrs.getAttributeFloatValue(ns, "fromYDelta", 0f),
                        attrs.getAttributeFloatValue(ns, "toXDelta", 1f),
                        attrs.getAttributeFloatValue(ns, "toYDelta", 1f));
'''
anim_branch += '''            } else if ("HNAAP".equals(android.os.Build.DEVICE)
                    && name.equals("springInterpolator")) {
                final android.app.Application app = android.app.ActivityThread.currentApplication();
                if (app == null || !"com.hihonor.camera".equals(app.getPackageName())) {
                    throw new InflateException("HONOR spring resources require the camera framework");
                }
                final String ns = "http://schemas.android.com/apk/res/androidhnext";
                try {
                    final Class<?> spring = app.getClassLoader().loadClass(
                            "com.hihonor.animation.dynamicanimation.interpolator.SpringInterpolator");
                    interpolator = (Interpolator) spring.getConstructor(float.class, float.class)
                            .newInstance(attrs.getAttributeFloatValue(ns, "stiffness", 800f),
                                    attrs.getAttributeFloatValue(ns, "damping", 15f));
                } catch (ReflectiveOperationException e) {
                    throw new InflateException("Cannot load HONOR spring interpolator", e);
                }
'''
anim_patched = anim_original.replace('        BaseInterpolator interpolator = null;', '        Interpolator interpolator = null;').replace(anim_anchor, anim_branch + anim_anchor)
anim_destination = out / 'AnimationUtils.java'
if not anim_destination.exists() or anim_destination.read_text() != anim_patched:
    anim_destination.write_text(anim_patched)


# Repair only HNAAP's reported charger capability; no charging-control writes.
battery_source = Path(sys.argv[1]) / 'frameworks/base/services/core/java/com/android/server/BatteryService.java'
battery_original = battery_source.read_text()
battery_anchor = '    private static int plugType(HealthInfo healthInfo) {'
assert battery_original.count(battery_anchor) == 1
battery_methods = (Path(sys.argv[1]) / 'device/honor/HNAAP/framework/charging-methods.java.inc').read_text()
touch_rate_methods = Path(__file__).with_name('HonorTouchRate.java.inc').read_text()
battery_update = '        traceBegin("HealthInfoUpdate");'
assert battery_original.count(battery_update) == 1
battery_boot_anchor = '''                updateBatteryWarningLevelLocked();
            }
        }
    }'''
assert battery_original.count(battery_boot_anchor) == 1, 'Review BatteryService.onBootPhase anchor'
battery_boot_replacement = '''                updateBatteryWarningLevelLocked();
            }
        } else if (phase == PHASE_BOOT_COMPLETED) {
            initHonorTouchRateController();
        }
    }'''
battery_patched = (battery_original
    .replace(battery_anchor, battery_methods + '\n' + touch_rate_methods + '\n' + battery_anchor)
    .replace(battery_update, battery_update + '\n        adjustHonorChargingLimits(info);')
    .replace(battery_boot_anchor, battery_boot_replacement))
battery_destination = out / 'BatteryService.java'
if not battery_destination.exists() or battery_destination.read_text() != battery_patched:
    battery_destination.write_text(battery_patched)
(out / 'honor-charging-capability.patch').write_text(''.join(difflib.unified_diff(battery_original.splitlines(True), battery_patched.splitlines(True), fromfile='a/frameworks/base/services/core/java/com/android/server/BatteryService.java', tofile='b/frameworks/base/services/core/java/com/android/server/BatteryService.java')))

# The OEM real sensor session uses a vendor descriptor with the AOSP v2 wire ABI.
provider_path = Path(sys.argv[1]) / 'frameworks/base/services/core/java/com/android/server/biometrics/sensors/fingerprint/aidl/FingerprintProvider.java'
provider_original = provider_path.read_text()
provider_anchor = '        mDaemon = mGetIFingerprint.apply(IFingerprint.DESCRIPTOR + "/" + mHalInstanceNameCurrent);'
assert provider_original.count(provider_anchor) == 1, 'Review fingerprint HAL bridge against updated provider'
provider_fix = '\n'.join([
    '        if (!mTestHalEnabled && "HNAAP".equals(android.os.SystemProperties.get("ro.product.device"))',
    '                && "default".equals(mHalInstanceNameCurrent)) {',
    '            mDaemon = HonorFingerprintBridge.connect();',
    '        } else {', provider_anchor, '        }'])
provider_patched = provider_original.replace(provider_anchor, provider_fix)
bridge = Path(__file__).with_name('HonorFingerprintBridge.java.inc').read_text()
end = provider_patched.rfind('}')
provider_patched = provider_patched[:end] + bridge + provider_patched[end:]
provider_dest = out / 'FingerprintProvider.java'
if not provider_dest.exists() or provider_dest.read_text() != provider_patched:
    provider_dest.write_text(provider_patched)

# The stock HD217 lux->level and level->panel mappings are piecewise linear.
# Keep their composition linear instead of fitting a different cubic curve.
brightness_source = Path(sys.argv[1]) / 'frameworks/base/services/core/java/com/android/server/display/BrightnessMappingStrategy.java'
brightness_original = brightness_source.read_text()
start = brightness_original.index('class SimpleMappingStrategy')
end = brightness_original.index('class PhysicalMappingStrategy', start)
section = brightness_original[start:end]
for old, new in [
    ('mSpline = Spline.createSpline(curve.first, curve.second);',
     'mSpline = "HNAAP".equals(android.os.Build.DEVICE)\n                    ? Spline.createLinearSpline(curve.first, curve.second)\n                    : Spline.createSpline(curve.first, curve.second);'),
    ('Spline spline = Spline.createSpline(mLux, mBrightness);',
     'Spline spline = "HNAAP".equals(android.os.Build.DEVICE)\n                    ? Spline.createLinearSpline(mLux, mBrightness)\n                    : Spline.createSpline(mLux, mBrightness);')]:
    assert section.count(old) == 1, 'Brightness strategy source changed; review linear stock curve adaptation'
    section = section.replace(old, new)
brightness_patched = brightness_original[:start] + section + brightness_original[end:]
brightness_destination = out / 'BrightnessMappingStrategy.java'
if not brightness_destination.exists() or brightness_destination.read_text() != brightness_patched:
    brightness_destination.write_text(brightness_patched)
(out/'honor-stock-brightness-curve.patch').write_text(''.join(difflib.unified_diff(brightness_original.splitlines(True), brightness_patched.splitlines(True), fromfile='a/frameworks/base/services/core/java/com/android/server/display/BrightnessMappingStrategy.java', tofile='b/frameworks/base/services/core/java/com/android/server/display/BrightnessMappingStrategy.java')))


# Original HNAAP cameraserver forwards its authenticated client identity to the
# vendor session. HONOR's SIT algorithm selection consumes UTF-16 byte metadata.
camera_path = 'frameworks/av/services/camera/libcameraservice/api2/CameraDeviceClient.cpp'
camera_original = (Path(sys.argv[1]) / camera_path).read_text()
camera_anchor = '    status_t err = mDevice->configureStreams(sessionParams, operatingMode);'
assert camera_original.count(camera_anchor) == 1, 'Camera configuration source changed'
camera_replacement = r'''    CameraMetadata honorSessionParams = sessionParams.isEmpty()
            ? CameraMetadata(1) : CameraMetadata(sessionParams);
    char device[PROPERTY_VALUE_MAX] = {};
    property_get("ro.product.device", device, "");
    if (std::string(device) == "HNAAP") {
        sp<VendorTagDescriptor> descriptor;
        const auto cache = VendorTagDescriptorCache::
                getGlobalVendorTagCache();
        uint32_t packageTag = 0;
        if (cache != nullptr &&
                cache->getVendorTagDescriptor(mDevice->getVendorTagId(), &descriptor) == OK &&
                descriptor != nullptr &&
                CameraMetadata::getTagFromName("com.hihonor.capture.metadata.packageName",
                        descriptor.get(), &packageTag) == OK) {
            // Match stock HwCamera3DeviceEx::UpdatePackageName: UTF-16 bytes,
            // no terminator. Never trust an application-provided package tag.
            const String16 packageName(getPackageName().c_str());
            camera_metadata_t* metadata = const_cast<camera_metadata_t*>(
                    honorSessionParams.getAndLock());
            set_camera_metadata_vendor_id(metadata, mDevice->getVendorTagId());
            honorSessionParams.unlock(metadata);
            const status_t identityStatus = honorSessionParams.update(packageTag,
                    reinterpret_cast<const uint8_t*>(packageName.c_str()),
                    packageName.size() * sizeof(char16_t));
            if (identityStatus != OK) {
                ALOGE("%s: Cannot forward HNAAP camera client identity: %d",
                        __FUNCTION__, identityStatus);
                return STATUS_ERROR(CameraService::ERROR_INVALID_OPERATION,
                        "Cannot configure vendor camera client identity");
            }
        }
    }
    status_t err = mDevice->configureStreams(honorSessionParams, operatingMode);'''
camera_patched = camera_original.replace(camera_anchor, camera_replacement)
camera_patched = camera_patched.replace('#include <camera/CameraUtils.h>',
        '#include <camera/CameraUtils.h>\n#include <camera/VendorTagDescriptor.h>\n#include <utils/String16.h>')
camera_destination = out / 'CameraDeviceClient.cpp'
if not camera_destination.exists() or camera_destination.read_text() != camera_patched:
    camera_destination.write_text(camera_patched)
(out / 'honor-camera-client-identity.patch').write_text(''.join(difflib.unified_diff(
    camera_original.splitlines(True), camera_patched.splitlines(True),
    fromfile='a/' + camera_path, tofile='b/' + camera_path)))

# Display-only white fingerprint backgrounds, separate from native sensor geometry.
import subprocess
subprocess.run([sys.executable, str(Path(__file__).with_name("prepare-honor-fingerprint-visuals.py")),
                sys.argv[1], str(out)], check=True)

# Keep cold overview inflation off the gesture critical path on HNAAP.
subprocess.run([sys.executable, str(Path(__file__).with_name("prepare-honor-launcher-startup.py")),
                sys.argv[1], str(out)], check=True)

# HNAAP home gesture: per-vsync drag application and no HOME-end screenshot.
subprocess.run([sys.executable, str(Path(__file__).with_name("prepare-honor-home-gesture.py")),
                sys.argv[1], str(out)], check=True)
