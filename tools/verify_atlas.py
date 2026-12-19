#!/usr/bin/env python3
"""Verify actual bundled atlas bytes and geographic coverage without Android."""
import pathlib,gzip,hashlib,sqlite3,tempfile,struct,sys,math
root=pathlib.Path(sys.argv[1]) if len(sys.argv)>1 else pathlib.Path('app/src/main/assets/atlas')
checks=0
def check(value,why):
 global checks
 assert value,why
 checks+=1
 print('PASS',why)
with tempfile.TemporaryDirectory() as td:
 for line in (root/'manifest.txt').read_text().splitlines():
  name,size,digest=line.split(';')
  path=root/name
  if path.is_file():
   compressed=path.read_bytes()
  elif name=='world.sqlite.gz' and root.resolve()==(pathlib.Path(__file__).resolve().parents[1]/'app/src/main/assets/atlas'):
   partdir=pathlib.Path(__file__).resolve().parents[1]/'app/atlas'
   compressed=b''.join((partdir/f'world.sqlite.gz.part-{i:03d}').read_bytes() for i in range(3))
   check(len(compressed)==18141301 and hashlib.sha256(compressed).hexdigest()=='628f84333a9a465f3d9027267006072c963ff8fbd9a81ce744bd782068e58ce7','split atlas reconstructed exactly')
  else:
   raise FileNotFoundError(path)
  raw=gzip.decompress(compressed)
  check(len(raw)==int(size) and hashlib.sha256(raw).hexdigest()==digest,'embedded asset SHA-256 and exact size: '+name)
  fn=pathlib.Path(td)/name.removesuffix('.gz');fn.write_bytes(raw)
  with sqlite3.connect(fn) as db:
   check(db.execute('PRAGMA integrity_check').fetchone()[0]=='ok','SQLite integrity')
   check(db.execute('SELECT count(*) FROM feature').fetchone()[0]==db.execute('SELECT count(*) FROM bounds').fetchone()[0],'complete spatial index')
   if name=='world.sqlite.gz':
    check(db.execute('SELECT count(*) FROM place').fetchone()[0]>170000,'world actual GeoNames populated places')
    check(db.execute('SELECT count(*) FROM feature WHERE layer=2').fetchone()[0]>50000,'world actual regional road features')
    check(db.execute('SELECT count(*) FROM feature WHERE layer=0').fetchone()[0]>4000,'world actual country polygon parts')
    for city,lat,lon in [('Milano',45.4642,9.19),('Roma',41.9028,12.4964),('Torino',45.07,7.6869),('Tokyo',35.6762,139.65),('New York',40.7128,-74.006),('Sydney',-33.8688,151.2093)]:
     road=db.execute('SELECT count(*) FROM bounds b JOIN feature f ON f.id=b.id WHERE f.layer=2 AND b.maxy>=? AND b.miny<=? AND b.maxx>=? AND b.minx<=?',(lat-.23,lat+.23,lon-.5,lon+.5)).fetchone()[0]
     places=db.execute('SELECT count(*) FROM place WHERE lat>=? AND lat<=? AND lon>=? AND lon<=?',(lat-.23,lat+.23,lon-.5,lon+.5)).fetchone()[0]
     check(road>0 and places>0,city+' actual regional map data')
    for blob, in db.execute('SELECT points FROM feature'):
     if len(blob)>3000000:raise AssertionError('Geometry exceeds renderer bound')
     pos=0;rings,=struct.unpack_from('>I',blob,pos);pos+=4
     assert 0<rings<=20000
     for r in range(rings):
      n,=struct.unpack_from('>I',blob,pos);pos+=4
      assert n>=2 and pos+n*8<=len(blob)
      pos+=n*8
     assert pos==len(blob)
    check(True,'every vector feature conforms to renderer format')
print('ATLAS DATA ASSERTIONS:',checks)
