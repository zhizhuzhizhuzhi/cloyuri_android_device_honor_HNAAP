LOCAL_PATH := device/honor/HNAAP
PRODUCT_SHIPPING_API_LEVEL := 36
# Stock 155 product_h/etc/prop/local.prop uses 560 for the native 1272x2800 panel.
PRODUCT_SYSTEM_PROPERTIES += ro.sf.lcd_density=560
# OEM network mode 69 is not an AOSP RILConstants value.
PRODUCT_SYSTEM_PROPERTIES += ro.telephony.default_network=26,26
# CN SKU fallback; a registered mobile network supplies the current country.
PRODUCT_SYSTEM_PROPERTIES += ro.boot.wificountrycode=CN
# Developer Options can opt in to NFC debug logging.
PRODUCT_SYSTEM_PROPERTIES += \
    persist.nfc.debug_enabled=false \
    persist.nfc.vendor_debug_enabled=false \
    persist.sys.cloyuri.nfc_debug_reset=false
PRODUCT_PACKAGES += HonorSettingsProviderOverlay HonorWifiOverlay
PRODUCT_PACKAGES += HonorNetworkStackOverlay
PRODUCT_USE_DYNAMIC_PARTITIONS := true
$(call inherit-product, $(SRC_TARGET_DIR)/product/virtual_ab_ota/launch_with_vendor_ramdisk.mk)
$(call inherit-product, device/cloyuri/sm8850-common/common.mk)
PRODUCT_PACKAGES += Camera2 hwservicemanager
# Stock avf_qcvm_manager launches trustedvm/oemvm through early_virtmgr.
# A disabled AVF apex contains only framework stubs and cannot start these VMs.
PRODUCT_AVF_ENABLED := true
# Stock HALs are contained in the prebuilt vendor/odm images.
# No placeholder vendor makefile or Xiaomi vendor package is inherited.

# Use the complete stock vendor ramdisk/DTB instead of generating an empty one.
PRODUCT_BUILD_VENDOR_BOOT_IMAGE := false

PRODUCT_PACKAGES += HonorHNAAPFrameworkOverlay HonorHNAAPSystemUIOverlay HonorCameraIconOverlay

# Stock audio policy reports a zero media maximum to the AOSP framework.
PRODUCT_SYSTEM_PROPERTIES += ro.config.media_vol_steps=30 ro.config.media_vol_default=8

# Stock CHI limits the HAL to two cameras without this framework capability flag.
PRODUCT_SYSTEM_PROPERTIES += ro.vendor.qti.va_aosp.support=1
# Cloyuri's CameraManager uses this key for the OEM auxiliary-camera allowlist.
PRODUCT_SYSTEM_PROPERTIES += vendor.camera.aux.packagelist=com.hihonor.camera,org.codeaurora.snapcam,android

PRODUCT_PACKAGES += honor_libc_secshared honor_libhidltransport honor_libhwbinder honor_libQSEEComAPI_system honor_libGPTEE_system_qti honor_vendor_qti_hardware_qseecom_1_0 honor_vendor_qti_hardware_qseecom-V1-ndk honor_vendor_honor_hardware_libteec_3_0 honor_vendor_honor_hardware_libteec-V2-ndk honor_tee_auth_daemon honor_tee_adapter_daemon

# Honor usb_port.rc owns the actual sysfs role writes.
PRODUCT_COPY_FILES += $(LOCAL_PATH)/init.honor.rc:$(TARGET_COPY_OUT_SYSTEM)/etc/init/init.honor.rc

# Keep USB ADB key authentication enabled in the distributable candidate.
PRODUCT_SYSTEM_PROPERTIES += ro.adb.secure=1

# Supply Qualcomm framework-to-vendor performance IPC, retaining stock policies.
PRODUCT_SOONG_NAMESPACES += vendor/qcom/common/system/perf
# Build QTI Power HAL against the display config ABI already supplied by stock vendor.
$(call soong_config_set,qtipower,display_config_interface,vendor.qti.hardware.display.config-V12-ndk)
PRODUCT_PACKAGES += perfservice QPerformance UxPerformance libqti_performance libqti-perfd-client_system
PRODUCT_COPY_FILES += \
    vendor/honor/HNAAP/proprietary/perf/perfservice.policy:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/seccomp_policy/perfservice.policy \
    vendor/qcom/common/system/perf/proprietary/system/etc/permissions/com.qualcomm.qti.Performance.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/permissions/com.qualcomm.qti.Performance.xml \
    vendor/qcom/common/system/perf/proprietary/system/etc/permissions/com.qualcomm.qti.UxPerformance.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/permissions/com.qualcomm.qti.UxPerformance.xml

PRODUCT_COPY_FILES += vendor/honor/HNAAP/proprietary/perf/perfservice.rc:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/init/perfservice.rc

# Camera port integration
PRODUCT_PACKAGES += HonorCamera honor_HwServiceHost libhonor_camera_legacy_abi honor_camera_libPostCamera_jni honor_camera_libServiceHost_jni honor_camera_libImageProcessService honor_camera_vendor_honor_hardware_camera_camResource_1_0 honor_camera_vendor_honor_hardware_camera_camResource_1_1 honor_camera_vendor_honor_hardware_camera_camResource_V1_ndk honor_camera_com_honor_camera_shdms_V1_ndk honor_camera_libsh_dms_adapt honor_camera_libExifCollector honor_camera_vendor_honor_hardware_camera_cfgsvr_1_0 honor_camera_vendor_honor_hardware_camera_cfgsvr_1_1 honor_camera_vendor_honor_hardware_camera_cfgsvr_1_2 honor_camera_vendor_honor_hardware_camera_cfgsvr_1_3 honor_camera_vendor_honor_hardware_camera_cfgsvr_1_4 honor_camera_vendor_honor_hardware_camera_cfgsvr_1_5 honor_camera_vendor_honor_hardware_camera_cfgsvr_V11_ndk honor_camera_libWaterMarkManager honor_camera_libHwAlgoParams honor_camera_libLivePhotoManager honor_camera_liblosmemorypool honor_camera_vendor_honor_hardware_camera_dme_V2_ndk honor_camera_libhwlog honor_camera_libhonorcust honor_camera_libc_camerabuffer
PRODUCT_COPY_FILES += vendor/honor/HNAAP/proprietary/camera/honor-framework-magic.jar:$(TARGET_COPY_OUT_SYSTEM_EXT)/framework/honor-framework-magic.jar
PRODUCT_COPY_FILES += vendor/honor/HNAAP/proprietary/camera/honor-servicehost.jar:$(TARGET_COPY_OUT_SYSTEM_EXT)/framework/honor-servicehost.jar
PRODUCT_COPY_FILES += vendor/honor/HNAAP/proprietary/camera/honor-postcamera.jar:$(TARGET_COPY_OUT_SYSTEM_EXT)/framework/honor-postcamera.jar
PRODUCT_COPY_FILES += vendor/honor/HNAAP/proprietary/camera/honor-camera-libraries.xml:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/permissions/honor-camera-libraries.xml
PRODUCT_COPY_FILES += vendor/honor/HNAAP/proprietary/camera/privapp-permissions-honor-camera.xml:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/permissions/privapp-permissions-honor-camera.xml
PRODUCT_PACKAGES += honor_camera_resources

PRODUCT_PACKAGES += HonorCameraPermissions
PRODUCT_PACKAGES += HonorCameraGalleryBridge

# Zygote preloads libqti_performance, whose JNI registration needs these classes.
PRODUCT_BOOT_JARS += QPerformance UxPerformance

PRODUCT_PACKAGES += honor_camera_legacy_path

# Original HONOR Java HiLog JNI used on the camera opened callback.
PRODUCT_PACKAGES += honor_camera_libhilog honor_camera_libhilog_jni

# Matched HD217 original automatic-brightness calibration.
PRODUCT_COPY_FILES += $(LOCAL_PATH)/display/display_id_4630947066336783251.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/displayconfig/display_id_4630947066336783251.xml
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/display/runtime/honor-lux.jar:$(TARGET_COPY_OUT_SYSTEM)/framework/honor-lux.jar \
    $(LOCAL_PATH)/display/stock/DualSensorConfig.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/honor-lux/DualSensorConfig.xml \
    $(LOCAL_PATH)/display/stock/LABCConfig_160_490_6p83_1272_x_2800_project_HD217_ver_100.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/honor-lux/LABCConfig.xml

# Avoid first-gesture JIT work in the high-refresh home/overview path.
PRODUCT_DEXPREOPT_SPEED_APPS += Launcher3QuickStep

# HONOR SOTER (HUKS/WeChat) & IFAA (Alipay) biometric payment stack.
PRODUCT_SYSTEM_PROPERTIES += \
    ro.product.fingerprintName=HONOR-Z252 \
    msc.config.support_hnpki=true \
    hw_mc.huks.support_soter=true \
    ro.config.support_mm_fp_pay=true

PRODUCT_PACKAGES += \
    org.ifaa.android.manager \
    honor-soter \
    HnPanPayService \
    HnSecurityServer \
    HonorSoterPermissions \
    honor-huks-framework-compat \
    honor-tee-auth \
    honor_libteec \
    honor_libhitrace \
    honor_libhiview \
    honor_libimonitor \
    honor_libxcollie \
    honor_libhwkeymaster_ca_htee \
    honor_libhwkeystore_jni

# Keep runtime bootclasspath metadata and ART boot-image inputs identical.
# These OEM framework classes are already required on the deployed bootclasspath.
PRODUCT_BOOT_JARS += org.ifaa.android.manager honor-soter honor-huks-framework-compat
PRODUCT_SYSTEM_SERVER_JARS += honor-tee-auth

PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/huks/honor-huks.xml:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/sysconfig/honor-huks.xml

# Runtime shared library declared by SystemUI.
PRODUCT_PACKAGES += \
    extphonelib \
    extphonelib.xml \
    ims-ext-common \
    ims_ext_common.xml

# Runtime shared library declared by Settings.
PRODUCT_PACKAGES += \
    qti-telephony-utils \
    qti_telephony_utils.xml

# The stock StrongBox HAL obtains attestation keys through Android RKP.
PRODUCT_SYSTEM_EXT_PROPERTIES += remote_provisioning.hostname=remoteprovisioning.googleapis.com

# Signed binary native-client authentication data; not plaintext XML.
PRODUCT_PACKAGES += \
    honor_native_packages_system \
    honor_native_packages_old_system \
    honor_native_packages_system_ext \
    honor_native_packages_old_system_ext

# SHA-256 of the AVB public key from signed stock 155 vbmeta (not its image hash).
# Used only by the opted-in keybox compatibility chain if TEE reports a zero key.
PRODUCT_SYSTEM_PROPERTIES += ro.cloyuri.attestation.boot_key_digest=83faf4e0dc7fc4e5e6196239a0d23a5413ba85a7096bbae57d6deb5c919700c5

# Qualcomm MMTEL service for IMS voice and SMS; retain the stock vendor modem HAL.
PRODUCT_SOONG_NAMESPACES += vendor/qcom/common/system/telephony
PRODUCT_PACKAGES += ims libimsmedia_jni HonorHNAAPTelephonyOverlay
PRODUCT_PACKAGES += HonorHNAAPCarrierConfigOverlay
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/ims/privapp-permissions-honor-ims.xml:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/permissions/privapp-permissions-honor-ims.xml \
    frameworks/native/data/etc/android.hardware.telephony.ims.xml:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/permissions/android.hardware.telephony.ims.xml

# Calibrated stock volumes, independent of AIDL device routing.
PRODUCT_COPY_FILES += $(LOCAL_PATH)/audio/audio_policy_engine_volumes.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/audio_policy_engine_volumes.xml

PRODUCT_PACKAGES += HonorHNAAPSettingsOverlay

# Native surface bridge required by QTI IMS video initialization.
PRODUCT_PACKAGES += libSurfaceUtil_jni

# Match stock init.qcom.sh MBN copy destination (vendor/odm are prebuilt).
PRODUCT_SYSTEM_PROPERTIES += persist.vendor.radio.mbn_path=/data/vendor/modem_config/

PRODUCT_PACKAGES += qti-telephony-hidl-wrapper datachannellib qti_telephony_hidl_wrapper.xml

# Do not cap camera-using application UIs to the camera capture rate.
PRODUCT_SYSTEM_PROPERTIES += debug.camera.limit_refresh_rate=false

# Pass QTI voice-session and other vendor parameters through the AIDL audio HAL.
PRODUCT_PACKAGES += libaudiohalvendorextn HonorQtiTelephonyService
PRODUCT_SYSTEM_EXT_PROPERTIES += ro.audio.ihaladaptervendorextension_enabled=true

# HONOR WIN device-specific hardware controls and overlays.
PRODUCT_PACKAGES += \
    charging_control_service \
    HonorChargingOverlay \
    cloyuri_honor_fan \
    touch_sampling_service \
    touch_sampling.conf \
    HonorTouchSamplingOverlay

# HONOR WIN framework/HAL compatibility switches and native UDFPS geometry.
PRODUCT_SYSTEM_PROPERTIES += \
    ro.cloyuri.compat.sensor_light_proximity_data=true \
    ro.cloyuri.compat.sensor_scalar=true \
    ro.cloyuri.compat.camera=true \
    ro.cloyuri.compat.charging_limits=true \
    ro.cloyuri.compat.fingerprint_bridge=true \
    ro.cloyuri.compat.fingerprint_geometry=true \
    ro.cloyuri.compat.hd217_panel=true \
    ro.cloyuri.compat.tilt_pickup=true \
    ro.cloyuri.compat.pocket_mode=true \
    ro.cloyuri.compat.linear_brightness=true \
    ro.cloyuri.compat.preserve_vibration_waveforms=true \
    ro.cloyuri.udfps.x=636 \
    ro.cloyuri.udfps.y=2127 \
    ro.cloyuri.udfps.radius=71

# Native recovery and userspace fastboot for the dedicated recovery partition.
PRODUCT_PACKAGES += \
    update_engine_sideload \
    fastbootd \
    android.hardware.fastboot-service.example_recovery \
    android.hardware.boot-service.qti.recovery

PRODUCT_BUILD_RECOVERY_IMAGE := true

PRODUCT_PACKAGES += HonorPocketMotion
