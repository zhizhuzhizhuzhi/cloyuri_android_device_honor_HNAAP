#!/usr/bin/env python3
"""Create a metadata-preserving tar of reviewed HNAAP vendor edits."""
import argparse,base64,io,json,stat,tarfile,sys,xml.etree.ElementTree as ET
from pathlib import Path
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('src',type=Path)
parser.add_argument('out',type=Path)
parser.add_argument('--sensor-bridge',type=Path)
parser.add_argument('--sensor-metadata',type=Path)
args=parser.parse_args()
if bool(args.sensor_bridge) != bool(args.sensor_metadata):
 parser.error('--sensor-bridge and --sensor-metadata must be supplied together')
src=args.src;out=args.out;out.mkdir(parents=True,exist_ok=True)
meta=[json.loads(s) for s in (src/'stock-vendor-metadata.jsonl').read_text().splitlines() if s.startswith('{')]
root='/data/local/tmp/honor-stock-vendor-view'
metadata={m['path'][len(root):].lstrip('/') or '.':m for m in meta}
original=(src/'stock-power.xml').read_text()
tree=ET.fromstring(original)
changed=False
for h in tree.findall('hal'):
 if h.findtext('name')=='android.hardware.power':
  assert h.findtext('version')=='6'; h.find('version').text='7';changed=True
assert changed
payload={
 'bin/hw/android.hardware.power-service':(src/'android.hardware.power-service-qti-runtime-check').read_bytes(),
 'etc/perf/perfconfigstore.xml':(src/'perfconfigstore.xml').read_bytes(),
 'etc/powerhint.xml':(src/'powerhint.xml').read_bytes(),
 'etc/vintf/manifest/power.xml':ET.tostring(tree,encoding='utf-8',xml_declaration=True)+b'\n'}
for name in ['etc/perf/perfconfigstore.xml','etc/powerhint.xml']: ET.fromstring(payload[name])

# A rebuilt AOSP bridge carries the sensor union compatibility fix while the
# rest of the original vendor image is retained. Keep OEM labels/owner/mode.
if args.sensor_bridge:
 name='lib64/libsensorndkbridge.so'
 matches=[json.loads(line) for line in args.sensor_metadata.read_text().splitlines()
          if line.startswith('{') and json.loads(line)['path']==root+'/'+name]
 assert len(matches)==1, 'Missing exact original sensor bridge metadata'
 metadata[name]=matches[0]
 payload[name]=args.sensor_bridge.read_bytes()
 assert payload[name].startswith(b'\x7fELF'), 'Not an ELF sensor bridge'

with tarfile.open(out/'patch.tar','w',format=tarfile.PAX_FORMAT) as t:
 for name,m in metadata.items():
  info=tarfile.TarInfo(name);info.uid=m['uid'];info.gid=m['gid'];info.mode=stat.S_IMODE(m['mode']);info.mtime=m['mtime_seconds']
  assert m['mtime_nanos']==0
  info.pax_headers={'SCHILY.xattr.'+k:base64.b64decode(v).decode('utf-8') for k,v in m['xattrs'].items()}
  if stat.S_ISDIR(m['mode']):info.type=tarfile.DIRTYPE;t.addfile(info)
  else:
   assert name in payload,name
   data=payload[name];info.size=len(data);t.addfile(info,io.BytesIO(data));p=out/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
assert set(payload)<=set(metadata)
print(json.dumps({'patched_files':list(payload),'metadata_entries':len(metadata),'tar':str(out/'patch.tar')}))
