#!/usr/bin/env python3
"""Validate generated image ZIP contents and the HNAAP fastboot plan, without flashing."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import zipfile

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('image_zip', type=Path)
p.add_argument('target_files', type=Path)
a = p.parse_args()
dynamic = set('system system_ext product vendor odm vendor_dlkm system_dlkm product_h ai_model ai_model_vendor cust preas version preload'.split())
expected = dynamic | {'boot', 'init_boot', 'vendor_boot', 'dtbo', 'vbmeta'}
errors = []
with zipfile.ZipFile(a.image_zip) as package, zipfile.ZipFile(a.target_files) as source:
    entries = package.namelist()
    if len(entries) != len(set(entries)):
        errors.append('duplicate ZIP entries')
    images = {n[:-4] for n in entries if n.endswith('.img')}
    if images != expected | {'super_empty'}:
        errors.append(f'unexpected image inventory: {sorted(images ^ (expected | {"super_empty"}))}')
    for name in images:
        actual, original = package.getinfo(name + '.img'), source.getinfo('IMAGES/' + name + '.img')
        if (actual.CRC, actual.file_size) != (original.CRC, original.file_size):
            errors.append(f'image differs from validated target-files: {name}')
    plan = package.read('fastboot-info.txt').decode()
    if plan != source.read('META/fastboot-info.txt').decode():
        errors.append('fastboot plan differs from target-files')
    counts = Counter()
    in_fastbootd = False
    super_updated = False
    for line in plan.splitlines():
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        if line == 'reboot fastboot':
            in_fastbootd = True
        elif line == 'update-super':
            if not in_fastbootd:
                errors.append('update-super before fastbootd')
            super_updated = True
        elif line.startswith('flash '):
            name = line.split()[-1]
            counts[name] += 1
            if name in dynamic and not (in_fastbootd and super_updated):
                errors.append(f'logical partition before fastbootd/update-super: {name}')
        elif line not in {'version 1', 'if-wipe erase userdata', 'if-wipe erase metadata'}:
            errors.append(f'unexpected instruction: {line}')
    if counts != Counter({name: 1 for name in expected}):
        errors.append(f'flash inventory/count mismatch: {dict(counts)}')
    invalid = package.testzip()
    if invalid:
        errors.append(f'ZIP CRC failure: {invalid}')
with a.image_zip.open('rb') as f:
    sha256 = hashlib.file_digest(f, 'sha256').hexdigest()
print(json.dumps({'archive': str(a.image_zip), 'bytes': a.image_zip.stat().st_size,
                  'sha256': sha256, 'package_checks_passed': not errors,
                  'errors': errors, 'bootability_verified': False}, indent=2))
raise SystemExit(bool(errors))
