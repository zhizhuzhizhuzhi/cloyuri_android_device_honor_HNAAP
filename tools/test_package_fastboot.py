#!/usr/bin/env python3
"""Regression test: package the configured images and reject tampered prebuilts."""
import importlib.util
import json
from pathlib import Path
import tempfile
from zipfile import ZipFile

spec = importlib.util.spec_from_file_location("packager", Path(__file__).with_name("package-fastboot.py"))
packager = importlib.util.module_from_spec(spec)
spec.loader.exec_module(packager)

with tempfile.TemporaryDirectory() as directory:
    root = Path(directory)
    product, soong = root / "out/product", root / "out/soong"
    stock = root / "vendor/honor/HNAAP/stock-155"
    patched = root / "vendor/honor/HNAAP/prebuilt"
    def put(path, data=b"fixture"):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    for relative in (
        "system_ext/bin/tee_auth_daemon", "system_ext/bin/tee_adapter_daemon",
        "system_ext/etc/selinux/system_ext_sepolicy.cil",
        "system_ext/priv-app/CloyuriGoogleServicesFramework/CloyuriGoogleServicesFramework.apk",
        "product/priv-app/CloyuriPhonesky/CloyuriPhonesky.apk",
        "product/apex/com.google.android.gmssystem.prodvic.apex",
        "product/overlay/HonorHNAAPFrameworkOverlay.apk", "system/etc/init/init.honor.rc",
    ):
        put(product / relative)
    for name, relative in (("crosvm", "bin/crosvm"), ("early_virtmgr", "bin/early_virtmgr"), ("libavf.so", "lib64/libavf.so")):
        put(product / "apex/com.android.virt" / relative)
        put(root / "vendor/honor/HNAAP/proprietary" / name)
    put(soong / ".intermediates/packages/modules/Virtualization/build/apex/com.android.virt/android_common_com.android.virt/apex_manifest_full.json",
        json.dumps({"provideNativeLibs": ["libavf.so"]}).encode())
    for partition in packager.PARTITIONS:
        put(product / (partition + ".img"))
    for partition in packager.STOCK_PARTITIONS:
        put(stock / (partition + ".img"), b"stock-" + partition.encode())
    put(stock / "SHA256SUMS", "".join(packager.sha(p) + "  " + p.name + "\n" for p in sorted(stock.glob("*.img"))).encode())
    put(stock / "SHA256SUMS-extra", b"")
    for partition in ("vendor", "odm"):
        put(patched / (partition + ".img"), b"patched-" + partition.encode())
    put(patched / "SHA256SUMS", "".join(packager.sha(p) + "  " + p.name + "\n" for p in sorted(patched.glob("*.img"))).encode())
    mapping = Path(__file__).parent.parent / "prebuilt-images.mk"
    put(root / "device/honor/HNAAP/prebuilt-images.mk", mapping.read_bytes())
    output = root / "update.zip"
    packager.package(root, product, soong, output)
    with ZipFile(output) as archive:
        assert archive.read("vendor.img") == b"patched-vendor"
        assert archive.read("odm.img") == b"patched-odm"
    put(patched / "odm.img", b"tampered")
    try:
        packager.package(root, product, soong, output)
    except ValueError as error:
        assert "Patched image checksum mismatch" in str(error)
    else:
        raise AssertionError("Tampered image was accepted")
print("Package image selection and checksum regression passed")
