# Initial bring-up scaffold; see README.md before building.
$(call inherit-product, $(SRC_TARGET_DIR)/product/core_64_bit_only.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/full_base_telephony.mk)
$(call inherit-product, device/honor/HNAAP/device.mk)
$(call inherit-product, vendor/aospa/target/product/aospa-target.mk)
PRODUCT_DEVICE := HNAAP
PRODUCT_NAME := aospa_HNAAP
PRODUCT_BRAND := HONOR
PRODUCT_MODEL := AAP-AN00
PRODUCT_MANUFACTURER := HONOR
