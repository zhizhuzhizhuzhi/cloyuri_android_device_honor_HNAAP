#!/usr/bin/env python3
"""Prepare verified local 155 backup images. Does not access/flash a device."""
import argparse,hashlib,json,shutil,subprocess,tempfile
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--backup',type=Path,required=True);p.add_argument('--stock-init-boot',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
manifest={x['partition']:x for x in json.loads((a.backup/'manifest.json').read_text())}
def digest(p):
 h=hashlib.sha256()
 with p.open('rb') as f:
  for b in iter(lambda:f.read(8*1024*1024),b''):h.update(b)
 return h.hexdigest()
for n in ['super','boot_a','vendor_boot_a','dtbo_a']:
 f=a.backup/(n+'.img');assert f.stat().st_size==manifest[n]['bytes'] and digest(f)==manifest[n]['sha256'],n+' backup mismatch'
assert digest(a.stock_init_boot)=='eec89961c379de2f58f26ad1e1c966c1ecec3bfe5a16f150e388211a2999e21e','Requires verified original 155 init_boot'
a.output.mkdir(parents=True,exist_ok=True)
if any(a.output.iterdir()):raise SystemExit('Output must be empty; refusing to overwrite existing inputs')
names='vendor odm vendor_dlkm system_dlkm product_h ai_model ai_model_vendor cust preas version preload'.split()
with tempfile.TemporaryDirectory(dir=a.output.parent) as tmp:
 args=['lpunpack']
 for n in names:args+=['-p',n+'_a']
 subprocess.run(args+[str(a.backup/'super.img'),tmp],check=True)
 for n in names:shutil.move(str(Path(tmp)/(n+'_a.img')),str(a.output/(n+'.img')))
for n in ['boot','vendor_boot','dtbo']:shutil.copyfile(a.backup/(n+'_a.img'),a.output/(n+'.img'))
shutil.copyfile(a.stock_init_boot,a.output/'init_boot.img')
(a.output/'SHA256SUMS').write_text(''.join(digest(f)+'  '+f.name+'\n' for f in sorted(a.output.glob('*.img'))))
print('Prepared stock images at',a.output)
