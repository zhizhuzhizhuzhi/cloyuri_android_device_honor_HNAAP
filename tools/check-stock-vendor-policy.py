#!/usr/bin/env python3
"""Offline reproduction of init's split-policy compilation; never accesses a device."""
from pathlib import Path
import argparse,json,subprocess
p=argparse.ArgumentParser();p.add_argument('source',type=Path);p.add_argument('stock_policy',type=Path);p.add_argument('output',type=Path);a=p.parse_args()
a.output.mkdir(parents=True,exist_ok=True)
product=a.source/'out-cloyuri-honor/target/product/HNAAP'
version=(a.stock_policy/'vendor/plat_sepolicy_vers.txt').read_text().strip()
genfs=(a.stock_policy/'vendor/genfs_labels_version.txt').read_text().strip()
plat=product/'system/etc/selinux'
inputs=[plat/'plat_sepolicy.cil',plat/f'mapping/{version}.cil']
optional=[plat/f'mapping/{version}.compat.cil']
for part in ['system_ext','product']:
 d=product/part/'etc/selinux'
 optional.extend([d/f'{part}_sepolicy.cil',d/f'mapping/{version}.cil'])
 if part=='system_ext':optional.append(d/f'mapping/{version}.compat.cil')
inputs.extend(x for x in optional if x.exists())
inputs.extend([a.stock_policy/'vendor/plat_pub_versioned.cil',a.stock_policy/'vendor/vendor_sepolicy.cil',plat/f'plat_sepolicy_genfs_{genfs}.cil'])
for f in inputs:
 if not f.is_file():raise SystemExit(f'Missing required policy input: {f}')
cmd=[str(a.source/'out-cloyuri-honor/host/linux-x86/bin/secilc'),str(inputs[0]),'-m','-M','true','-G','-N','-c','33',*map(str,inputs[1:]),'-o',str(a.output/'combined-policy'),'-f',str(a.output/'file-contexts')]
r=subprocess.run(cmd,capture_output=True,text=True)
(a.output/'secilc.log').write_text(r.stdout+r.stderr)
report={'vendor_policy_version':version,'vendor_genfs_version':genfs,'kernel_policy_version':33,'command':cmd,'exit_code':r.returncode,'split_policy_compilation_passed':r.returncode==0,'device_modified':False}
(a.output/'result.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps({k:v for k,v in report.items() if k!='command'},indent=2));print((r.stdout+r.stderr)[:6000])
raise SystemExit(r.returncode)
