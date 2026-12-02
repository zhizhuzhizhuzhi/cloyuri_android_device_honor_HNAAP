#!/usr/bin/env python3
"""Check HONOR packaging completeness; this is not a bootability test."""
import argparse
import hashlib
import json
import struct
from pathlib import Path
import zipfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('target_files', type=Path)
parser.add_argument('--stock', type=Path, required=True)
args = parser.parse_args()
stock_parts = 'boot init_boot vendor_boot dtbo vendor odm vendor_dlkm system_dlkm product_h ai_model ai_model_vendor cust preas version preload'.split()
dynamic = set('system system_ext product vendor odm vendor_dlkm system_dlkm product_h ai_model ai_model_vendor cust preas version preload'.split())
expected_ab = dynamic | {'boot', 'init_boot', 'vendor_boot', 'dtbo', 'vbmeta'}
def digests(stream, payload_size):
    full = hashlib.sha256()
    payload = hashlib.sha256()
    offset = 0
    tail = b''
    for data in iter(lambda: stream.read(8 * 1024 * 1024), b''):
        full.update(data)
        if offset < payload_size:
            payload.update(data[:payload_size-offset])
        offset += len(data)
        tail = data[-64:]
    return full.hexdigest(), payload.hexdigest(), tail, offset

def footer_size(footer):
    magic, major, minor, original_size, vbmeta_offset, vbmeta_size = struct.unpack('!4s2L3Q28x', footer)
    if magic != b'AVBf' or major != 1:
        raise ValueError('Missing or unsupported AVB footer')
    return original_size

image_checks = {}

errors = []
with zipfile.ZipFile(args.target_files) as archive:
    names = set(archive.namelist())
    for part in sorted(expected_ab):
        if f'IMAGES/{part}.img' not in names:
            errors.append(f'missing image: {part}')
    def properties(name):
        return dict(line.split('=', 1) for line in archive.read(name).decode().splitlines() if '=' in line and not line.startswith('#'))
    misc = properties('META/misc_info.txt')
    ab = set(archive.read('META/ab_partitions.txt').decode().split())
    if ab != expected_ab:
        errors.append(f'A/B partition mismatch: missing={sorted(expected_ab-ab)}, extra={sorted(ab-expected_ab)}')
    if set(misc.get('dynamic_partition_list', '').split()) != dynamic:
        errors.append('dynamic_partition_list mismatch')
    if set(misc.get('super_qti_dynamic_partitions_partition_list', '').split()) != dynamic:
        errors.append('qti dynamic group mismatch')
    for part in stock_parts:
        name = f'IMAGES/{part}.img'
        if name not in names:
            continue
        with archive.open(name) as stream, (args.stock / f'{part}.img').open('rb') as original:
            original.seek(-64, 2)
            payload_size = footer_size(original.read(64))
            original.seek(0)
            built_full, built_payload, footer, built_size = digests(stream, payload_size)
            stock_full, stock_payload, _, stock_size = digests(original, payload_size)
            same_image = built_full == stock_full
            same_payload = built_payload == stock_payload and footer_size(footer) == payload_size
            image_checks[part] = {'same_complete_image': same_image, 'same_payload': same_payload,
                                 'payload_bytes': payload_size, 'packaged_sha256': built_full}
            # Make intentionally regenerates AVB hash footers for these four prebuilts.
            resign_allowed = part in {'boot', 'init_boot', 'vendor_boot', 'dtbo'}
            if not same_image and not (resign_allowed and same_payload and built_size == stock_size):
                errors.append(f'unexpected stock image content change: {part}')
    for part in ['userdata', 'metadata', 'xbl', 'abl', 'persist']:
        if f'IMAGES/{part}.img' in names:
            errors.append(f'unexpected device state/firmware image: {part}')
print(json.dumps({'archive': str(args.target_files), 'packaging_checks_passed': not errors,
                  'errors': errors, 'stock_image_checks': image_checks,
                  'avb_descriptor_verification': 'separate avbtool verify_image required',
                  'bootability_verified': False}, indent=2))
raise SystemExit(bool(errors))
