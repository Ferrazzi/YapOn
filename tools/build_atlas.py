#!/usr/bin/env python3
"""Build a redistributable, offline atlas from locally obtained public datasets.
No downloads at build or Android runtime. See MAPPE_OFFLINE.md for source URLs.
"""
import argparse, gzip, hashlib, json, math, sqlite3, struct, zipfile, pathlib, shutil
P=argparse.ArgumentParser()
P.add_argument('source',type=pathlib.Path);P.add_argument('out',type=pathlib.Path)
P.add_argument('--osm',type=pathlib.Path);a=P.parse_args();a.out.mkdir(parents=True,exist_ok=True)
def source(name): return a.source/(name+'.geojson')
def geometry(g):
    t=g['type']; x=g['coordinates']
    if t=='Polygon': yield x
    elif t=='MultiPolygon': yield from x
    elif t=='LineString': yield [x]
    elif t=='MultiLineString':
        for l in x:yield [l]
def points(rings):
    b=bytearray(struct.pack('>I',len(rings)))
    for ring in rings:
        b.extend(struct.pack('>I',len(ring)))
        for x,y,*_ in ring:b.extend(struct.pack('>ii',round(x*100000),round(y*100000)))
    return bytes(b)
def bbox(rings):
    x=[p[0] for r in rings for p in r];y=[p[1] for r in rings for p in r]
    return min(x),max(x),min(y),max(y)
def new_db(path):
    if path.exists():path.unlink()
    d=sqlite3.connect(path)
    d.executescript('''PRAGMA page_size=4096;PRAGMA journal_mode=OFF;PRAGMA synchronous=OFF;
    CREATE TABLE meta(key TEXT PRIMARY KEY,value TEXT);
    CREATE TABLE feature(id INTEGER PRIMARY KEY,layer INTEGER NOT NULL,rank INTEGER NOT NULL,name TEXT NOT NULL,points BLOB NOT NULL,minx REAL,maxx REAL,miny REAL,maxy REAL);
    CREATE VIRTUAL TABLE bounds USING rtree(id,minx,maxx,miny,maxy);
    CREATE TABLE place(id INTEGER PRIMARY KEY,name TEXT,country TEXT,lat REAL,lon REAL,pop INTEGER);
    CREATE INDEX places_lat ON place(lat);
    ''')
    return d
def feature(d,layer,rank,name,rings):
    if not rings or any(len(r)<2 for r in rings): return
    b=bbox(rings);p=points(rings)
    if len(p)>3_000_000:return
    q=d.execute('INSERT INTO feature(layer,rank,name,points,minx,maxx,miny,maxy) VALUES(?,?,?,?,?,?,?,?)',(layer,rank,(name or '')[:160],p,*b))
    d.execute('INSERT INTO bounds VALUES(?,?,?,?,?)',(q.lastrowid,*b))
def meta(d,**fields):d.executemany('INSERT INTO meta VALUES (?,?)',[(k,str(v)) for k,v in fields.items()])
def compact(d,path,out):
    d.commit();d.execute('VACUUM'); assert d.execute('PRAGMA integrity_check').fetchone()[0]=='ok'
    d.close()
    with path.open('rb') as i,gzip.GzipFile(filename='',mode='wb',fileobj=out.open('wb'),compresslevel=7,mtime=0) as o:shutil.copyfileobj(i,o)
    print(out.name,out.stat().st_size,'bytes; raw',path.stat().st_size)
    return (out.name,path.stat().st_size,hashlib.sha256(path.read_bytes()).hexdigest())
world=a.source/'world.sqlite';d=new_db(world)
for layer,name in [(0,'ne_10m_admin_0_countries'),(4,'ne_50m_admin_0_countries'),(1,'ne_10m_lakes'),(2,'ne_10m_roads')]:
    collection=json.load(source(name).open())
    n=0
    for f in collection['features']:
        p=f['properties'];g=f['geometry']
        if not g:continue
        for r in geometry(g):
            if layer==2:
                t=p.get('type') or '';rank=0 if t=='Major Highway' else 1 if t=='Secondary Highway' else 2
                if t.startswith('Ferry'):continue
                feature(d,layer,rank,p.get('name') or '',r)
            else:feature(d,layer,0,p.get('NAME_IT') or p.get('NAME') or p.get('name_it') or p.get('name') or '',r)
            n+=1
    print(name,n)
# Actual populated places, independent of user GPS, from GeoNames worldwide.
# Only name/country/lat/lon/population are retained; no private/user data.
with zipfile.ZipFile(a.source/'cities1000.zip') as z,z.open('cities1000.txt') as f:
    rows=[]
    for raw in f:
        x=raw.decode('utf-8').rstrip('\n').split('\t')
        if len(x)<19:continue
        try:
            lat,lon=float(x[4]),float(x[5]);pop=int(x[14] or 0)
            if not(-90<=lat<=90 and -180<=lon<=180):continue
            rows.append((x[1][:120],x[8][:2],lat,lon,pop))
        except ValueError:continue
        if len(rows)>=5000:d.executemany('INSERT INTO place(name,country,lat,lon,pop) VALUES(?,?,?,?,?)',rows);rows=[]
    d.executemany('INSERT INTO place(name,country,lat,lon,pop) VALUES(?,?,?,?,?)',rows)
print('Places',d.execute('SELECT count(*) FROM place').fetchone()[0])
meta(d,version=19,source='Natural Earth + GeoNames',coverage='Worldwide regional overview, main roads and populated places',credit='Natural Earth · GeoNames (CC BY 4.0)',detail='none')
manifest=[compact(d,world,a.out/'world.sqlite.gz')]
# Optional separate derived OSM road database; use only complete authorized extract.
if a.osm and a.osm.is_file():
    data=json.load(a.osm.open());stamp=data.get('osm3s',{}).get('timestamp_osm_base','')
    ways=[w for w in data.get('elements',[]) if w.get('type')=='way' and w.get('geometry')]
    if len(ways)<1000 or data.get('remark'):raise RuntimeError('Incomplete OSM extract')
    p=a.source/'detail.sqlite';d=new_db(p)
    for w in ways:
        tags=w.get('tags',{});kind=tags.get('highway','');name=tags.get('name','')
        rank=0 if kind.startswith(('motorway','trunk','primary')) else 1 if kind.startswith(('secondary','tertiary')) else 2
        coords=[[v['lon'],v['lat']] for v in w['geometry'] if 'lat' in v and 'lon' in v]
        if len(coords)>=2:feature(d,3,rank,name,[coords])
    print('OSM detail roads',len(ways))
    meta(d,version=19,source='OpenStreetMap/Overpass API',credit='© OpenStreetMap contributors (ODbL)',coverage='Milano e area circostante (45.34–45.66 N; 8.94–9.37 E); selezione strade',minx=8.94,maxx=9.37,miny=45.34,maxy=45.66,timestamp=stamp)
    manifest.append(compact(d,p,a.out/'detail.sqlite.gz'))
else:
    (a.out/'detail.sqlite.gz').unlink(missing_ok=True)
with (a.out/'manifest.txt').open('w',encoding='utf-8') as f:
    for name,size,digest in manifest:f.write(f'{name};{size};{digest}\n')
