# HONOR WIN, 155 stock-vendor bring-up; no Xiaomi device inheritance.
CLOYURI_EDITION := GApps
$(call inherit-product, $(SRC_TARGET_DIR)/product/core_64_bit_only.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/aosp_base_telephony.mk)
$(call inherit-product, device/honor/HNAAP/device.mk)
PRODUCT_NAME := cloyuri_HNAAP
PRODUCT_DEVICE := HNAAP
PRODUCT_BRAND := HONOR
PRODUCT_MANUFACTURER := HONOR
PRODUCT_MODEL := AAP-AN00
PRODUCT_SYSTEM_NAME := cloyuri_HNAAP
PRODUCT_SYSTEM_BRAND := HONOR
PRODUCT_SYSTEM_MODEL := AAP-AN00
$(call inherit-product, vendor/cloyuri/config/common.mk)
$(call inherit-product, vendor/cloyuri-gapps/config/minimal.mk)

# CLO workspace also carries these compatibility modules in hardware/lineage.
PRODUCT_SOURCE_ROOT_DIRS += -prebuilts/misc/protobuf_vendorcompat
# HONOR stock fstab uses FBE/KeyMint, not legacy cryptfshw HIDL.
PRODUCT_SOURCE_ROOT_DIRS += -vendor/qcom/opensource/commonsys/cryptfs_hw
# No FM HAL is declared by the captured HONOR VINTF manifests.
PRODUCT_SOURCE_ROOT_DIRS += -vendor/qcom/opensource/commonsys/fm
# Optional CLO recorder requires unavailable C2PA interfaces; not selected here.
PRODUCT_SOURCE_ROOT_DIRS += -vendor/codeaurora/commonsys/packages/apps/SoundRecorder
# Optional qvirt test client requires a Rust interface absent from this checkout.
PRODUCT_SOURCE_ROOT_DIRS += -vendor/qcom/opensource/crosvm-gunyah/qvirtservice/test_client
# Retain stock vendor virtualization services; do not build this incomplete CLO stack.
PRODUCT_SOURCE_ROOT_DIRS += -vendor/qcom/opensource/crosvm-gunyah
# Incomplete optional QSPA source; the stock vendor image supplies its own stack.
PRODUCT_SOURCE_ROOT_DIRS += -vendor/qcom/opensource/core-utils-vendor/qspainterface
# Other devices' vendor modules must not install alongside HONOR stock HALs.
PRODUCT_SOURCE_ROOT_DIRS += -device/xiaomi -vendor/xiaomi
# Stock vendor supplies GNSS; generic QTI regular/wearable variants collide.
PRODUCT_SOURCE_ROOT_DIRS += -hardware/qcom/gps
PRODUCT_SOURCE_ROOT_DIRS += -vendor/qcom/common/vendor/gps-legacy

# The SM8850 CAF stack belongs to the independent pudding product.
PRODUCT_SOURCE_ROOT_DIRS += -device/xiaomi/pudding -device/xiaomi/sm8850-common -vendor/xiaomi/pudding -vendor/xiaomi/sm8850-common -hardware/qcom-caf -vendor/qcom/sm8850 -hardware/xiaomi-telephony -vendor/qcom/opensource/libvmmem -vendor/qcom/opensource/libqspa -vendor/qcom/opensource/interfaces/fm/aidl
