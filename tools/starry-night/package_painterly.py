"""Freeze the painterly deliverable without rebuilding, launching, or deploying."""
from pathlib import Path
import hashlib,json,shutil,zipfile

ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'out/starry-painterly'
DELIVERY=ROOT.parents[1]/'交付/星夜画师-油画层次与笔触精修-20261207'
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def put(p,relative):
    target=DELIVERY/relative;target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,target)

def main():
    DELIVERY.mkdir(parents=True,exist_ok=True)
    if (ROOT/'docs/starry-night-vfx/painterly-delivery.md').is_file():
        put(ROOT/'docs/starry-night-vfx/painterly-delivery.md','README.md')
    builds={}
    for mode,name in [('full','vangogh-0.1.0.jar'),('lab','vangogh-starry-vfx-lab-0.1.0.jar')]:
        artifact=ROOT/'dist'/name;digest=sha(artifact)
        path=next(p for p in sorted((ROOT/'out/local-builds').glob('*-'+mode+'/metadata.json'),reverse=True)
                  if json.loads(p.read_text('utf-8')).get('artifact',{}).get('sha256')==digest)
        metadata=json.loads(path.read_text('utf-8'))
        assert all(sha(Path(s['path']))==s['sha256'] for s in metadata['sources'])
        with zipfile.ZipFile(artifact) as archive:
            for resource in (ROOT/'src/main/resources').rglob('*'):
                if not resource.is_file():continue
                key=resource.relative_to(ROOT/'src/main/resources').as_posix()
                if mode=='lab' and not(key.startswith('assets/vangogh/') or key=='pack.mcmeta'):continue
                assert archive.read(key)==resource.read_bytes(),key
        put(artifact,'候选包/'+name);put(artifact.with_suffix('.jar.sha256'),'候选包/'+name+'.sha256')
        put(path,'验证/'+mode+'-build-metadata.json')
        builds[mode]={'file':'候选包/'+name,'bytes':artifact.stat().st_size,'sha256':digest}
    evidence=json.loads((OUT/'visual/preview-evidence.json').read_text())
    assert evidence['sourceSha256']==sha(ROOT/'src/main/java/com/immortaladdon/vangogh/vfx/StarryScene.java')
    result=json.loads((OUT/'native/run-result.json').read_text())
    assert result['passed'] and result['restored'] and result['exitCode']==0
    plan=json.loads((OUT/'native/prepare-plan.json').read_text('utf-8'))
    assert plan['fullJar']['sha256']==builds['full']['sha256']
    for name in ['starry-night-720p20-audio-offline.mp4','starry-night-720p20-offline.mp4','minecraft-standard-5fps-sampled.mp4','minecraft-low-5fps-sampled.mp4']:
        put(OUT/'visual'/name,'预览/'+name)
    for name in ['preview-evidence.json','audio-mix-evidence.json','gpu-coverage.json','workbench-check.json','native-capture-video.json']:
        put(OUT/'visual'/name,'验证/'+name)
    for path in (OUT/'visual/workbench').iterdir():
        if path.is_file() and path.suffix in ['.html','.js','.gz','.png','.bin','.md']:put(path,'工作台/'+path.name)
    for name in ['cpu-overhaul.log','cpu-scene.log','cpu-painterly.log','baseline-materials.log','cpu-seams.log','cpu-landscape.log','native-statistics.json','artifact-diff.json','StarryScene.patch']:
        put(OUT/name,'验证/'+name)
    for name in ['run-result.json','probe-result.json','probe-events.log','frames.csv','runtime-before.json','runtime-after.json','minecraft-latest.log']:
        put(OUT/'native'/name,'验证/Forge/'+name)
    for path in (ROOT/'docs/starry-night-vfx').glob('*.md'):put(path,'说明/'+path.name)
    with zipfile.ZipFile(DELIVERY/'源码与工具.zip','w',zipfile.ZIP_DEFLATED) as archive:
        inputs=[]
        for folder in ['src','tools','docs']:
            inputs += [p for p in (ROOT/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts]
        inputs += [ROOT/'README.md',ROOT/'.gitignore']
        for path in sorted(inputs):archive.write(path,path.relative_to(ROOT).as_posix())
    (DELIVERY/'候选信息.json').write_text(json.dumps({'builds':builds,'sourceSha256':evidence['sourceSha256'],'newSnapshots':0,'deployed':False,'pushed':False,'directImageInspection':False},ensure_ascii=False,indent=2),'utf-8')
    manifest=[{'path':p.relative_to(DELIVERY).as_posix(),'bytes':p.stat().st_size,'sha256':sha(p)} for p in sorted(DELIVERY.rglob('*')) if p.is_file() and p.name!='manifest.json']
    (DELIVERY/'manifest.json').write_text(json.dumps({'files':manifest},ensure_ascii=False,indent=2),'utf-8')
    print(json.dumps({'delivery':str(DELIVERY),'files':len(manifest),'bytes':sum(x['bytes'] for x in manifest),'builds':builds},ensure_ascii=False,indent=2))
if __name__=='__main__':main()
