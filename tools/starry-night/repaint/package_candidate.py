"""Freeze the refined candidate and matching evidence without deploying it."""
from pathlib import Path
import hashlib,json,shutil,zipfile

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-repaint'
DELIVERY=ROOT.parents[1]/'交付/星夜画师-生图油画全量重制-20261207'
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def read(p):return json.loads(p.read_text('utf-8'))
def write(p,value):p.write_text(json.dumps(value,ensure_ascii=False,indent=2)+'\n','utf-8')
def put(p,name):
    target=DELIVERY/name;target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,target)

def main():
    DELIVERY.mkdir(parents=True,exist_ok=True)
    artifacts={}
    for mode,name in [('full','vangogh-0.1.0.jar'),('lab','vangogh-starry-vfx-lab-0.1.0.jar')]:
        jar=ROOT/'dist'/name;digest=sha(jar)
        meta_path=next(p for p in sorted((ROOT/'out/local-builds').glob('*-'+mode+'/metadata.json'),reverse=True)
                      if read(p).get('artifact',{}).get('sha256')==digest)
        meta=read(meta_path);assert meta['status']=='success'
        assert all(sha(Path(p['path']))==p['sha256'] for p in meta['sources'])
        put(jar,'候选包/'+name);put(jar.with_suffix('.jar.sha256'),'候选包/'+name+'.sha256')
        put(meta_path,'验证/'+mode+'-build.json')
        artifacts[mode]={'file':'候选包/'+name,'bytes':jar.stat().st_size,'sha256':digest}
    native=read(OUT/'native/run-result.json');plan=read(OUT/'native/prepare-plan.json')
    assert native['passed'] and native['restored'] and native['exitCode']==0
    assert plan['fullJar']['sha256']==artifacts['full']['sha256']
    inputs=read(OUT/'qa-inputs.json');assert all(sha(ROOT/p)==h for p,h in inputs['sourceHashes'].items())
    assert read(OUT/'workbench-check.json')['passed']
    assert read(OUT/'combat-checks/report.json')['status']=='pass'
    diff=read(OUT/'artifact-diff.json');assert diff['candidateSha256']==artifacts['full']['sha256'] and diff['allCommonClassesIdentical']
    formal=ROOT.parents[2];before=read(OUT/'formal-before.json')
    paths=[p for d in ['mods','config'] for p in (formal/d).rglob('*') if p.is_file()]+[formal/'options.txt']
    after={str(p.relative_to(formal)):sha(p) for p in paths if p.is_file()}
    write(OUT/'formal-after.json',after);assert after==before,'Formal files changed; inspect and report before packaging'
    for p in (OUT/'visual').glob('*.mp4'):put(p,'预览/'+p.name)
    for p in (OUT/'visual/workbench').iterdir():
        if p.is_file():put(p,'工作台/'+p.name)
    for name in ['qa-inputs.json','geometry-check.log','refinement-check.log','gpu-check.json','workbench-check.json','artifact-diff.json','native-videos.json','final-input-audit.json','atlas-import.json','formal-before.json','formal-after.json']:
        put(OUT/name,'验证/'+name)
    for name in ['run-result.json','prepare-plan.json','probe-result.json','probe-events.log','frames.csv','runtime-before.json','runtime-after.json','minecraft-latest.log']:
        put(OUT/'native'/name,'验证/Forge/'+name)
    for p in (OUT/'combat-checks').glob('*'):
        if p.is_file():put(p,'验证/打击与封包/'+p.name)
    for p in (OUT/'generation').rglob('*'):
        if p.is_file():put(p,'生图素材/'+p.relative_to(OUT/'generation').as_posix())
    for name in ['oil_atlas.png','knife_mask.png']:
        put(ROOT/'src/main/resources/assets/vangogh/textures/vfx'/name,'生图素材/游戏图集/'+name)
    for p in (OUT/'visual').glob('*-formed.png'):put(p,'预览/'+p.name)
    put(ROOT.parents[1]/'文档/任务提示词/星夜画师-梵高技能特效提示词.md','说明/原始视觉规范.md')
    info={'artifacts':artifacts,'deployed':False,'pushed':False,'newSnapshots':0,'nativePassed':True,'nativeRestored':True,
          'directImageInspection':False,'subjectiveArtApproval':False,'commonClassesByteIdentical':diff['commonClassesChecked'],
          'formalFilesUnchanged':len(before),'previousCandidateSha256':diff['previousSha256'],'previousArtRejectedByUser':True,'newGeneratedSources':4,'supplementaryVillageRequest':'failed_or_unknown, not retried'}
    write(DELIVERY/'候选信息.json',info)
    probe=native['probe']
    artifact_text='\n'.join('- **'+('完整职业包' if mode=='full' else '独立演示包')+'**：['+p['file']+']('+p['file']+')，'+f"{p['bytes']:,}"+' 字节；SHA-256：`'+p['sha256']+'`。' for mode,p in artifacts.items())
    native_text=(f"固定 full 的实际 Forge 运行记录 {probe['frames']:,} 帧，领域有效 {probe['activeFrames']:,} 帧，打击绘制 {probe['combatFrames']} 帧，"
                 f"领域峰 {probe['peakVertices']:,} 顶点、打击峰 {probe['combatPeakVertices']:,} 顶点，GL 错误 {probe['glErrorFrames']}。"
                 f"四阶段为蓝/蓝/黄/黄，生产 shader 真实注册并绘制，后处理/泛光/场景重光照次数均为 0。"
                 f"技能结束后客户端和服务端清理通过，集成服务器正常保存、退出码 0，受管文件树完全恢复；新增快照 0，正式 {len(before)} 个 mods/config/options 文件哈希一致。")
    text=(ROOT/'docs/starry-night-vfx/repaint-delivery.md').read_text('utf-8').replace('@@ARTIFACTS@@',artifact_text).replace('@@NATIVE@@',native_text)
    (DELIVERY/'README.md').write_text(text,'utf-8')
    (ROOT/'docs/starry-night-vfx/repaint-verified.md').write_text(text,'utf-8')
    with zipfile.ZipFile(DELIVERY/'源码与工具.zip','w',zipfile.ZIP_DEFLATED) as archive:
        for folder in ['src','tools','docs']:
            for p in (ROOT/folder).rglob('*'):
                if p.is_file() and '__pycache__' not in p.parts:archive.write(p,p.relative_to(ROOT).as_posix())
        archive.write(ROOT/'README.md','README.md')
    write(DELIVERY/'manifest.json',{'files':[{'path':p.relative_to(DELIVERY).as_posix(),'bytes':p.stat().st_size,'sha256':sha(p)}
        for p in sorted(DELIVERY.rglob('*')) if p.is_file() and p.name!='manifest.json']})
    print(json.dumps({'delivery':str(DELIVERY),'artifacts':artifacts,'formalFilesUnchanged':len(before)},ensure_ascii=False,indent=2))

if __name__=='__main__':main()
