LOCAL_PATH := device/honor/HNAAP
PRODUCT_SHIPPING_API_LEVEL := 36
PRODUCT_USE_DYNAMIC_PARTITIONS := true
$(call inherit-product, $(SRC_TARGET_DIR)/product/virtual_ab_ota/launch_with_vendor_ramdisk.mk)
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

# Zygote preloads libqti_performance, whose JNI registration needs these classes.
PRODUCT_BOOT_JARS += QPerformance UxPerformance

PRODUCT_PACKAGES += honor_camera_legacy_path

# Original HONOR Java HiLog JNI used on the camera opened callback.
PRODUCT_PACKAGES += honor_camera_libhilog honor_camera_libhilog_jni

# Matched HD217 original automatic-brightness calibration.
PRODUCT_COPY_FILES += $(LOCAL_PATH)/display/display_id_4630947066336783251.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/displayconfig/display_id_4630947066336783251.xml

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
    HonorHuksService \
    honor_libteec \
    honor_libhitrace \
    honor_libhiview \
    honor_libimonitor \
    honor_libxcollie \
    honor_libhwkeymaster_ca_htee \
    honor_libhwkeystore_jni

PRODUCT_BOOT_JARS += org.ifaa.android.manager
