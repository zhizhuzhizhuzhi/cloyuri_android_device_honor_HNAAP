This private preload adapts the matched stock Android 16 native ICameraService
vtable to the current Android 17 client. Only HwServiceHost loads it. The factory
wraps calls originating in HwServiceHost, libImageProcessService.so, and
libHwAlgoParams.so; modern libcamera_client consumers receive the modern object.

Metadata/vendor-tag calls pass through the current service with the caller's
attribution unchanged. Rotation override 0 is supported. Legacy capture-device
and extra OEM methods return UNKNOWN_TRANSACTION pending a separate ABI audit;
this is not a complete camera capture compatibility layer.

The generated source follows the stock transaction order recorded in
artifacts/camera-framework-test/camera-binder-abi.json. Regenerate using
 tools/generate-honor-camera-legacy-abi.py <current-generated-ICameraService.h>
and review signature changes before updating the platform branch.

Validated with real stock ServiceHost metadata queries in its original enforcing
hwservicehost domain, UID1047, GID1005 and original supplemental groups. The
original APK, system libcamera_client and vendor camera binaries are unchanged.
The diagnostic identity launcher is retained outside the product module list.
