#!/usr/bin/env python3
"""Generate offline artifact inventory and notices from resolved runtime artifacts.
Usage: python3 tools/generate-notices.py app-inventory.tmp.json runner-inventory.tmp.json GRADLE_HOME/caches/modules-2/files-2.1 /path/to/epl-v10.html [/path/to/protobuf-LICENSE]
This is evidence collection, not a legal compliance certification.
"""
import hashlib, io, json, re, sys, zipfile
from html.parser import HTMLParser
from pathlib import Path
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parent.parent
cache=Path(sys.argv[3])
epl=Path(sys.argv[4]).read_bytes()
protobuf=Path(sys.argv[5]).read_bytes() if len(sys.argv)>5 else None
def digest(b):return hashlib.sha256(b).hexdigest()
class TextParser(HTMLParser):
    def __init__(self): super().__init__(); self.chunks=[]; self.skip=0
    def handle_starttag(self,tag,attrs):
        if tag in ('script','style'):self.skip+=1
        elif tag in ('p','div','li','br','h1','h2','h3','tr'):self.chunks.append('\n')
    def handle_endtag(self,tag):
        if tag in ('script','style'):self.skip=max(0,self.skip-1)
        elif tag in ('p','div','li','h1','h2','h3','tr'):self.chunks.append('\n')
    def handle_data(self,data):
        if not self.skip:self.chunks.append(data)
def as_text(raw,name):
    s=raw.decode('utf-8',errors='replace')
    if name.endswith(('.html','.htm')):
        parser=TextParser();parser.feed(s);s=''.join(parser.chunks)
    return s.strip()
def notices(blob,prefix=''):
    try:
        with zipfile.ZipFile(io.BytesIO(blob)) as z:
            for f in z.infolist():
                if f.is_dir() or f.file_size>2_000_000:continue
                name=f.filename; b=name.rsplit('/',1)[-1].lower()
                if (re.match(r'^(license|licence|notice|copyright|about\.html|third[-_ ]party)',b) and not b.endswith('.class')):
                    yield prefix+name,as_text(z.read(f),b)
                elif name=='classes.jar' or (name.startswith('libs/') and name.endswith('.jar')):
                    yield from notices(z.read(f),prefix+name+'!')
    except zipfile.BadZipFile: return
def pom_data(group,artifact,version):
    paths=list((cache/group/artifact/version).glob('*/*.pom'))
    if not paths:return [],'', ''
    doc=ET.parse(paths[0]).getroot(); ns={'m':'http://maven.apache.org/POM/4.0.0'}
    licences=[{'name':l.findtext('m:name',default='',namespaces=ns),'url':l.findtext('m:url',default='',namespaces=ns)} for l in doc.findall('m:licenses/m:license',ns)]
    if not licences:
        parent=doc.find("m:parent",ns)
        if parent is not None:
            pg,pa,pv=(parent.findtext("m:"+k,default="",namespaces=ns) for k in ("groupId","artifactId","version"))
            if pg and pa and pv and (pg,pa,pv)!=(group,artifact,version):
                inherited,_,_=pom_data(pg,pa,pv)
                licences=[dict(l,name=l["name"]+f" (inherited from {pg}:{pa}:{pv})") for l in inherited]
    return licences,doc.findtext('m:url',default='',namespaces=ns),doc.findtext('m:scm/m:url',default='',namespaces=ns)
def generate(inventory,module):
    target=root/module/'src/main/assets/licenses'; target.mkdir(parents=True,exist_ok=True)
    textdir=target/'text';textdir.mkdir(exist_ok=True)
    used=set()
    def put(content):
        if not content.strip():return None
        raw=content.encode();sha=digest(raw);(textdir/(sha+'.txt')).write_bytes(raw);used.add(sha+'.txt'); return sha
    apache_path=Path('/usr/share/common-licenses/Apache-2.0')
    apache=apache_path.read_text() if apache_path.exists() else ''
    if not apache:
        # app/runner both link AndroidX dependencies which ship the same license
        for entry in inventory:
            for name,t in notices(Path(entry['file']).read_bytes()):
                if 'Apache License' in t[:300] and 'Version 2.0' in t[:300] and len(t)>8000:
                    apache=t;break
            if apache:break
    apache_ref=put(apache)
    entries=[]
    for item in inventory:
        g,a,v=(item[k] for k in ('group','artifact','version'))
        path=Path(item['file']);blob=path.read_bytes()
        lic,site,scm=pom_data(g,a,v)
        refs=[]
        for name,t in notices(blob):
            ref=put(t)
            if ref:refs.append({'name':name,'sha256':ref})
        if apache_ref and any('apache' in l['name'].lower() for l in lic):
            refs.append({'name':'Apache License 2.0','sha256':apache_ref})
        if a=="datastore-preferences-external-protobuf" and protobuf:
            ref=put(protobuf.decode("utf-8"))
            refs.append({"name":"Upstream Protocol Buffers license reference (main/LICENSE; exact repackaged source revision not established)","sha256":ref})
        if a=='ecj':
            ref=put(as_text(epl,'epl.html'))
            refs.append({'name':'Eclipse Public License 1.0 (www.eclipse.org/legal/epl-v10.html)','sha256':ref})
        # deduplicate per component, preserve actual notice source path
        refs=list({(r['sha256'],r['name']):r for r in refs}.values())
        if not lic and g.startswith('androidx.'):
            lic=[{'name':'Apache-2.0 (AndroidX project-level reference; POM did not declare)','url':'https://www.apache.org/licenses/LICENSE-2.0'}]
            if apache_ref:refs.append({'name':'Apache License 2.0','sha256':apache_ref})
        repo='https://dl.google.com/dl/android/maven2/' if g.startswith(('androidx.','com.android.')) else 'https://repo.maven.apache.org/maven2/'
        entries.append({'coordinate':f'{g}:{a}:{v}','artifact':path.name,'artifactSha256':digest(blob),'licenses':lic,'project':site,'scm':scm,'repository':repo,'notices':refs})
    if module=='app':
        entries.append({'coordinate':'Android SDK platform 36.1 stubs','artifact':'android-stubs.jar','licenses':[{'name':'Google Android SDK terms (separate from open-source licenses)','url':'https://developer.android.com/studio/terms'}],'project':'https://developer.android.com/studio','scm':'','notices':[]})
    (target/'index.json').write_text(json.dumps(entries,indent=2,ensure_ascii=False)+'\n')
    for p in textdir.glob('*.txt'):
        if p.name not in used:p.unlink()
    print(module,len(entries),'components;',len(used),'distinct notice texts;',sum(not e['licenses'] for e in entries),'missing POM declarations;',sum(not e['notices'] for e in entries),'without collected full text')
for path,module in zip(sys.argv[1:3],('app','runner')):generate(json.loads(Path(path).read_text()),module)
