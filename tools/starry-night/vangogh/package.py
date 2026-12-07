"""Freeze the new Van Gogh specification, its artifacts and matching evidence."""
from pathlib import Path
import hashlib,json,shutil,zipfile

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-vangogh'
DELIVERY=ROOT.parents[1]/'交付/星夜画师-梵高双态技能重构-20261207'
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def put(p,name):
    t=DELIVERY/name;t.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,t)
def main():
    DELIVERY.mkdir(parents=True,exist_ok=True)
    artifacts={}
    for mode,name in [('full','vangogh-0.1.0.jar'),('lab','vangogh-starry-vfx-lab-0.1.0.jar')]:
        jar=ROOT/'dist'/name;digest=sha(jar)
        meta_path=next(p for p in sorted((ROOT/'out/local-builds').glob('*-'+mode+'/metadata.json'),reverse=True)
                      if json.loads(p.read_text('utf-8')).get('artifact',{}).get('sha256')==digest)
        meta=json.loads(meta_path.read_text('utf-8'));assert meta['status']=='success'
        assert all(sha(Path(x['path']))==x['sha256'] for x in meta['sources'])
        put(jar,'候选包/'+name);put(jar.with_suffix('.jar.sha256'),'候选包/'+name+'.sha256')
        put(meta_path,'验证/'+mode+'-build.json')
        artifacts[mode]={'file':'候选包/'+name,'bytes':jar.stat().st_size,'sha256':digest}
    native=json.loads((OUT/'native/run-result.json').read_text('utf-8'))
    assert native['passed'] and native['restored'] and native['exitCode']==0
    plan=json.loads((OUT/'native/prepare-plan.json').read_text('utf-8'))
    final_native=json.loads((OUT/'final-handshake-screen/native/run-result.json').read_text('utf-8'))
    final_plan=json.loads((OUT/'final-handshake-screen/native/prepare-plan.json').read_text('utf-8'))
    lineage=json.loads((OUT/'final-handshake-diff.json').read_text('utf-8'))
    assert final_native['passed'] and final_native['restored'] and final_native['exitCode']==0
    assert final_plan['fullJar']['sha256']==lineage['finalSha256']==artifacts['full']['sha256']
    assert plan['fullJar']['sha256']==lineage['visualInputSha256']
    assert lineage['allRenderingAndGameplayClassesIdentical']
    inputs=json.loads((OUT/'qa-inputs.json').read_text('utf-8'))
    assert all(sha(ROOT/p)==h for p,h in inputs['sourceHashes'].items())
    installed=ROOT.parents[2]/'mods/vangogh-0.1.0.jar'
    with zipfile.ZipFile(installed) as a,zipfile.ZipFile(ROOT/'dist/vangogh-0.1.0.jar') as b:
        an,bn=set(a.namelist()),set(b.namelist())
        compare={'installedSha256':sha(installed),'candidateSha256':artifacts['full']['sha256'],
                 'changed':sorted(n for n in an&bn if a.read(n)!=b.read(n)),
                 'added':sorted(bn-an),'removed':sorted(an-bn),
                 'unchanged':len([n for n in an&bn if a.read(n)==b.read(n)])}
        assert a.read('com/immortaladdon/vangogh/VgNetwork.class')==b.read('com/immortaladdon/vangogh/VgNetwork.class')
        assert a.read('com/immortaladdon/vangogh/StarryVfxNetwork$Packet.class')==b.read('com/immortaladdon/vangogh/StarryVfxNetwork$Packet.class')
    (OUT/'artifact-diff.json').write_text(json.dumps(compare,ensure_ascii=False,indent=2),'utf-8')
    put(ROOT/'docs/starry-night-vfx/vangogh-delivery.md','README.md')
    for p in (OUT/'visual').glob('*.mp4'):put(p,'预览/'+p.name)
    for p in (OUT/'visual/workbench').iterdir():
        if p.is_file():put(p,'工作台/'+p.name)
    for name in ['qa-inputs.json','geometry-check.log','gpu-check.json','workbench-check.json','artifact-diff.json','native-videos.json','final-handshake-diff.json']:
        p=OUT/name
        if p.exists():put(p,'验证/'+name)
    for name in ['run-result.json','prepare-plan.json','probe-result.json','probe-events.log','frames.csv','runtime-before.json','runtime-after.json','minecraft-latest.log']:
        put(OUT/'native'/name,'验证/Forge/'+name)
        put(OUT/'final-handshake-screen/native'/name,'验证/最终包短验证/'+name)
    for name in ['combat-vangogh.md','oilpaint-renderer-material.md']:
        put(ROOT/'docs/starry-night-vfx'/name,'说明/'+name)
    put(ROOT/'docs/vangogh-spec-qa.md','说明/逐条QA.md')
    for name in ['run-result.json','probe-events.log','minecraft-latest.log']:
        put(OUT/'final-handshake/native'/name,'验证/首次短验证警告页停留/'+name)
    for folder in ['landscape-checks','combat-checks']:
        if (OUT/folder).exists():
            for p in (OUT/folder).rglob('*'):
                if p.is_file() and p.suffix in ['.json','.txt','.log','.java','.py']:put(p,'验证/'+folder+'/'+p.relative_to(OUT/folder).as_posix())
    for p in (ROOT/'out/starry-oilpaint/pigment').glob('*.json'):put(p,'验证/材质/'+p.name)
    with zipfile.ZipFile(DELIVERY/'源码与工具.zip','w',zipfile.ZIP_DEFLATED) as archive:
        for folder in ['src','tools','docs']:
            for p in (ROOT/folder).rglob('*'):
                if p.is_file() and '__pycache__' not in p.parts:archive.write(p,p.relative_to(ROOT).as_posix())
        archive.write(ROOT/'README.md','README.md')
    info={'artifacts':artifacts,'deployed':False,'pushed':False,'directImageInspection':False,
          'newSnapshots':0,'existingProtocolsUnchanged':True,'newOptionalVisualChannels':['domain_paint:1','paint_vfx:1'],
          'nativePassed':True,'nativeRestored':True,'subjectiveArtApproval':False,
          'fullVisualRunInputSha256':lineage['visualInputSha256'],'finalArtifactNativeSmokePassed':True,
          'finalArtifactDeltaFromVisualInput':lineage['changed']}
    (DELIVERY/'候选信息.json').write_text(json.dumps(info,ensure_ascii=False,indent=2),'utf-8')
    files=[{'path':p.relative_to(DELIVERY).as_posix(),'bytes':p.stat().st_size,'sha256':sha(p)}
           for p in sorted(DELIVERY.rglob('*')) if p.is_file() and p.name!='manifest.json']
    (DELIVERY/'manifest.json').write_text(json.dumps({'files':files},ensure_ascii=False,indent=2),'utf-8')
    print(json.dumps({'delivery':str(DELIVERY),'artifacts':artifacts,'files':len(files)},ensure_ascii=False,indent=2))
if __name__=='__main__':main()
