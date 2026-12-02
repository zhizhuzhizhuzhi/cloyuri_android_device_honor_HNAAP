#!/usr/bin/env python3
from pathlib import Path
import json,base64,stat,sys
p=Path(sys.argv[1]);metas={}
for line in (p/'stock-vendor-full-stat.txt').read_text().splitlines():
 a=line.split('|',9);assert len(a)==10
 mode,uid,gid,mtime,size,nlink,ino,dev,rdev,path=a;mode=int(mode,16)
 assert stat.S_ISREG(mode) or stat.S_ISDIR(mode) or stat.S_ISLNK(mode)
 metas[path]={'path':path,'mode':mode,'uid':int(uid),'gid':int(gid),'mtime_seconds':int(mtime),'mtime_nanos':0,'size':int(size),'nlink':int(nlink),'ino':int(ino),'dev':int(dev),'rdev':0,'xattrs':{}}
for block in (p/'stock-vendor-full-xattrs.txt').read_text().split('\n\n'):
 if not block.strip():continue
 lines=block.splitlines();path=lines[0][8:];assert path in metas
 for line in lines[1:]:
  name,value=line.split('=',1)
  if name=='security.capability':continue
  assert name=='security.selinux',name
  assert value.startswith('"') and value.endswith('"');value=value[1:-1].encode()+b'\0'
  metas[path]['xattrs'][name]=base64.b64encode(value).decode()
for line in (p/'stock-vendor-capabilities.jsonl').read_text().splitlines():
 m=json.loads(line);metas[m['path']]['xattrs']=m['xattrs']
checked=0
for line in (p/'stock-vendor-full-metadata.jsonl').read_text().splitlines():
 if not line.startswith('{'):continue
 m=json.loads(line)
 if stat.S_ISLNK(m['mode']):continue
 assert metas[m['path']]['xattrs']==m['xattrs'],m['path'];checked+=1
out=p/'stock-vendor-full-metadata-verified.jsonl';out.write_text(''.join(json.dumps(m)+'\n' for m in metas.values()))
print(len(metas),'entries;',checked,'xattr captures cross-checked;',sum(stat.S_ISLNK(m['mode']) for m in metas.values()),'symlinks')
