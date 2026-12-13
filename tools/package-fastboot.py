#!/usr/bin/env python3
"""Validate and package a Fastbootd update for the HONOR WIN stock boot chain."""
import argparse
import hashlib
import json
import re
from pathlib import Path
import struct
import tempfile
from zipfile import ZIP_STORED, ZipFile

PARTITIONS = ('system', 'system_ext', 'product')
STOCK_PARTITIONS = ('vendor', 'odm', 'vendor_dlkm', 'system_dlkm', 'product_h',
                    'ai_model', 'ai_model_vendor', 'cust', 'preas', 'version', 'preload')
GROUP_LIMIT = 16722690048


def sha(path):
    with path.open('rb') as file:
        return hashlib.file_digest(file, 'sha256').hexdigest()


def logical_size(path):
    with path.open('rb') as file:
        header = file.read(28)
    if not header:
        raise ValueError(f'Empty image: {path}')
    if len(header) == 28 and struct.unpack_from('<I', header)[0] == 0xed26ff3a:
        block_size, blocks = struct.unpack_from('<II', header, 12)
        return block_size * blocks
    return path.stat().st_size


def package(root, product, soong, output):
    stock = root / 'vendor/honor/HNAAP'
    required = (
        'system_ext/bin/tee_auth_daemon',
        'system_ext/bin/tee_adapter_daemon',
        'system_ext/etc/selinux/system_ext_sepolicy.cil',
        'system_ext/priv-app/CloyuriGoogleServicesFramework/CloyuriGoogleServicesFramework.apk',
        'product/priv-app/CloyuriPhonesky/CloyuriPhonesky.apk',
        'product/apex/com.google.android.gmssystem.prodvic.apex',
        'product/overlay/HonorHNAAPFrameworkOverlay.apk',
        'system/etc/init/init.honor.rc',
    )
    for path in required:
        if not (product / path).is_file():
            raise ValueError(f'Missing installed component: {path}')
    for path in ('system/etc/init/init.honor-diag.rc', 'system/etc/honor-usb-diag.sh'):
        if (product / path).exists():
            raise ValueError(f'Unexpected diagnostic component: {path}')
    for name, relative in (
        ('crosvm', 'bin/crosvm'),
        ('early_virtmgr', 'bin/early_virtmgr'),
        ('libavf.so', 'lib64/libavf.so'),
    ):
        if sha(product / 'apex/com.android.virt' / relative) != sha(stock / 'proprietary' / name):
            raise ValueError(f'Unexpected AVF component: {name}')
    export = soong / ('.intermediates/packages/modules/Virtualization/build/apex/'
                      'com.android.virt/android_common_com.android.virt/apex_manifest_full.json')
    if 'libavf.so' not in json.loads(export.read_text()).get('provideNativeLibs', []):
        raise ValueError('The AVF APEX does not export libavf.so')

    images = {p: product / f'{p}.img' for p in PARTITIONS}
    stock_images = stock / 'stock-155'
    images.update({p: stock_images / f'{p}.img' for p in STOCK_PARTITIONS})
    mapping = root / 'device/honor/HNAAP/prebuilt-images.mk'
    patched = dict(re.findall(r'^HONOR_PREBUILT_(VENDOR|ODM) := (\S+)$',
                              mapping.read_text(), re.MULTILINE))
    if set(patched) != {'VENDOR', 'ODM'}:
        raise ValueError('Incomplete HONOR prebuilt image mapping')
    images.update({p.lower(): root / path for p, path in patched.items()})
    sizes = {p: logical_size(f) for p, f in images.items()}
    if sum(sizes.values()) > GROUP_LIMIT:
        raise ValueError(f'HONOR dynamic partition group exceeds {GROUP_LIMIT} bytes')

    checksums = {}
    for name in ('SHA256SUMS', 'SHA256SUMS-extra'):
        for line in (stock_images / name).read_text().splitlines():
            digest, filename = line.split(maxsplit=1)
            checksums[Path(filename.lstrip('*')).name] = digest
    patched_checksums = {}
    for line in (root / 'vendor/honor/HNAAP/prebuilt/SHA256SUMS').read_text().splitlines():
        digest, filename = line.split(maxsplit=1)
        patched_checksums[filename] = digest
    entries = {}
    for partition, image in images.items():
        digest = sha(image)
        if partition in ('vendor', 'odm'):
            if patched_checksums.get(image.name) != digest:
                raise ValueError(f'Patched image checksum mismatch: {image.name}')
        elif partition in STOCK_PARTITIONS:
            if checksums.get(image.name) != digest:
                raise ValueError(f'OEM image checksum mismatch: {image.name}')
        entries[partition] = {
            'file': f'{partition}.img',
            'bytes': image.stat().st_size,
            'logical_bytes': sizes[partition],
            'sha256': digest,
        }
    manifest = {
        'device': 'HNAAP',
        'model': 'AAP-AN00',
        'stock_base': '10.0.0.155',
        'slot': 'a',
        'images': entries,
    }
    android_info = 'require board=canoe|HNAAP|hnaap|AAP-AN00|AAP_AN00\n'
    fastboot_info = 'version 1\nreboot fastboot\n' + ''.join(
        f'flash {partition}\n' for partition in images)
    readme = (
        'Cloyuri OS Fastboot update for HONOR WIN (HNAAP / AAP-AN00).\n'
        'Requires the matching stock 10.0.0.155 firmware and the existing Cloyuri boot chain.\n'
        'Confirm the device is on slot A and there is no pending snapshot merge.\n'
        'With the device connected in bootloader Fastboot, use current Android Platform-Tools:\n'
        f'  fastboot --slot a --skip-secondary --skip-reboot update {output.name}\n'
        'The update contains Cloyuri system images and the matched OEM logical partitions.\n'
        'After checking the result, reboot with fastboot reboot.\n'
    )
    with tempfile.TemporaryDirectory(prefix='.honor-fastboot-', dir=output.parent) as work:
        temporary = Path(work) / output.name
        with ZipFile(temporary, 'w', ZIP_STORED) as archive:
            for partition, path in images.items():
                archive.write(path, entries[partition]['file'])
            archive.writestr('android-info.txt', android_info)
            archive.writestr('fastboot-info.txt', fastboot_info)
            archive.writestr('README.txt', readme)
            archive.writestr('manifest.json', json.dumps(manifest, indent=2) + '\n')
            archive.writestr('SHA256SUMS', ''.join(
                f'{item["sha256"]}  {item["file"]}\n' for item in manifest['images'].values()))
        with ZipFile(temporary) as archive:
            if archive.testzip() is not None:
                raise ValueError('HONOR Fastboot ZIP failed CRC verification')
        digest = sha(temporary)
        temporary.replace(output)
        output.with_suffix('.zip.sha256').write_text(f'{digest}  {output.name}\n')
    print(output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('root', 'product-out', 'soong-out', 'output'):
        parser.add_argument('--' + name, required=True, type=Path)
    args = parser.parse_args()
    package(args.root, args.product_out, args.soong_out, args.output)


if __name__ == '__main__':
    main()
