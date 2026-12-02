#!/usr/bin/env python3
"""Rebuild vendor from captured OEM metadata; retain all content except four edits."""
from pathlib import Path
import subprocess,sys,json,re,hashlib,tarfile,stat,base64,io,os
stock,patch,metadata,work,host=map(Path,sys.argv[1:]);work.mkdir(parents=True,exist_ok=True)
def run(*a):
 r=subprocess.run(list(map(str,a)),capture_output=True,text=True)
 if r.returncode:raise RuntimeError(str(a)+'\n'+r.stdout[-4000:]+'\n'+r.stderr[-4000:])
 return r.stdout
avb=host/'avbtool';mkfs=host/'mkfs.erofs';fsck=host/'fsck.erofs';dump=host/'dump.erofs'
info=run(avb,'info_image','--image',stock);(work/'original-avb.txt').write_text(info)
partition_size=stock.stat().st_size;props=re.findall(r"    Prop: (\S+) -> '(.*)'",info);salt=re.search(r'Salt:\s+(\w+)',info).group(1)
old=work/'original-extracted';new=work/'patched-extracted'
run(fsck,'--overwrite','--extract='+str(old),stock)
with tarfile.open(patch) as t:payload={m.name:t.extractfile(m).read() for m in t if m.isfile()}
meta=[json.loads(l) for l in metadata.read_text().splitlines()];prefix='/data/local/tmp/honor-stock-vendor-view';hardlinks={}
with tarfile.open(work/'vendor.tar','w',format=tarfile.PAX_FORMAT) as t:
 for m in meta:
  name=m['path'][len(prefix):].lstrip('/') or '.';p=old/name;st=p.lstat()
  assert stat.S_IFMT(st.st_mode)==stat.S_IFMT(m['mode']),name
  ti=tarfile.TarInfo(name);ti.uid=m['uid'];ti.gid=m['gid'];ti.mode=stat.S_IMODE(m['mode']);ti.mtime=m['mtime_seconds']
  assert m['mtime_nanos']==0
  ti.pax_headers={'SCHILY.xattr.'+k:base64.b64decode(v).decode('utf-8',errors='surrogateescape') for k,v in m['xattrs'].items()}
  if stat.S_ISDIR(m['mode']):ti.type=tarfile.DIRTYPE;t.addfile(ti)
  elif stat.S_ISLNK(m['mode']):ti.type=tarfile.SYMTYPE;ti.linkname=os.readlink(p);t.addfile(ti)
  else:
   assert st.st_size==m['size'],name
   key=(m['dev'],m['ino'])
   if m['nlink']>1 and key in hardlinks and name not in payload:
    ti.type=tarfile.LNKTYPE;ti.linkname=hardlinks[key];t.addfile(ti)
   else:
    data=payload.get(name)
    if data is None:
     ti.size=st.st_size
     with p.open('rb') as f:t.addfile(ti,f)
    else:ti.size=len(data);t.addfile(ti,io.BytesIO(data))
    hardlinks[key]=name
image=work/'vendor-qti.img'
if image.exists():image.unlink()
run(mkfs,'--tar=f','-zlz4hc,12','-T1533657660','--preserve-mtime',image,work/'vendor.tar')
run(fsck,image);run(fsck,'--overwrite','--extract='+str(new),image)
def manifest(root):
 result={}
 for p in root.rglob('*'):
  name=p.relative_to(root).as_posix();st=p.lstat()
  if stat.S_ISREG(st.st_mode):result[name]=('file',hashlib.sha256(p.read_bytes()).hexdigest())
  elif stat.S_ISLNK(st.st_mode):result[name]=('symlink',str(p.readlink()))
  elif stat.S_ISDIR(st.st_mode):result[name]=('dir',)
  else:raise AssertionError(name)
 return result
before=manifest(old);after=manifest(new)
assert set(before)==set(after),'Unexpected file list change'
assert {k for k in before if before[k]!=after[k]}==set(payload),'Unexpected contents changed'
for name,data in payload.items():assert (new/name).read_bytes()==data,name
for m in meta:
 name=m['path'][len(prefix):].lstrip('/') or '.'
 if name not in payload and name not in ['.','bin','bin/hw','etc','etc/perf','etc/vintf','etc/vintf/manifest']:continue
 text=run(dump,'--path='+('/' if name=='.' else '/'+name),image)
 assert re.search(r'Uid:\s+'+str(m['uid'])+r'\s+Gid:\s+'+str(m['gid'])+r'\s+Access:\s+0?'+format(stat.S_IMODE(m['mode']),'o'),text),(name,text)
 (work/(name.replace('/','_').replace('.','root')+'.metadata.txt')).write_text(text)
fs_size=image.stat().st_size
args=[avb,'add_hashtree_footer','--image',image,'--partition_name','vendor','--partition_size',str(partition_size),'--hash_algorithm','sha256','--salt',salt,'--algorithm','NONE','--do_not_generate_fec']
for k,v in props:args+=['--prop',k+':'+v]
run(*args);run(fsck,image)
report={'image':str(image),'size':image.stat().st_size,'fs_size':fs_size,'sha256':hashlib.sha256(image.read_bytes()).hexdigest(),'original_entries':len(before),'captured_metadata_entries':len(meta),'changed_files':sorted(payload),'partition_size_unchanged':image.stat().st_size==partition_size,'avb_properties_preserved':props}
(work/'validation.json').write_text(json.dumps(report,indent=2)+'\n');print(json.dumps(report))
