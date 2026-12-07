"""Freeze the verified material candidate, review images, recordings and build identity."""
from pathlib import Path
import hashlib,json,shutil,zipfile

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-material-fix'
DELIVERY=ROOT.parents[1]/'交付/星夜画师-移动闪烁与完整贴图修复-20261207'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
read=lambda p:json.loads(p.read_text('utf-8'))
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n','utf-8')
def put(p,name):
    target=DELIVERY/name;target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,target)

def main():
    native=read(OUT/'native/run-result.json');plan=read(OUT/'native/prepare-plan.json');diff=read(OUT/'artifact-diff.json')
    assert native['passed'] and native['restored'] and native['exitCode']==0
    assert native['probe']['materialSamplerPassed'] and native['probe']['materialMotionPassed']
    assert read(OUT/'workbench-check.json')['passed'] and read(OUT/'motion-check.json')['passed']
    audit=read(OUT/'visual-inspection.json');assert audit['directImageInspection'] and audit['nativeSequenceInspected']
    for name,digest in read(OUT/'qa-inputs.json')['sourceHashes'].items():assert sha(ROOT/name)==digest,name
    assert diff['allCommonClassesIdentical'] and diff['combatSceneUnchanged'] and not diff['removed']
    formal=ROOT.parents[2];before=read(OUT/'formal-before.json')
    files=[p for folder in ['mods','config'] for p in (formal/folder).rglob('*') if p.is_file()]+[formal/'options.txt']
    after={str(p.relative_to(formal)):sha(p) for p in files if p.is_file()}
    comparison=read(OUT/'formal-comparison.json')
    differences=[n for n in before.keys()|after.keys() if before.get(n)!=after.get(n)]
    assert after==read(OUT/'formal-after.json'),'Formal files changed again after final comparison'
    assert set(differences)=={x['path'] for x in comparison['changed']}
    assert all(n.replace('\\','/') in {'config/oculus.properties','config/orderguard-last.json'} for n in differences)
    assert all(before.get(n)==after.get(n) for n in before.keys()|after.keys() if n.replace('\\','/').startswith('mods/') or n=='options.txt')
    unchanged=len(before)-len(differences)
    DELIVERY.mkdir(parents=True,exist_ok=True);artifacts={}
    for mode,name in [('full','vangogh-0.1.0.jar'),('lab','vangogh-starry-vfx-lab-0.1.0.jar')]:
        jar=ROOT/'dist'/name;digest=sha(jar)
        metadata=next(p for p in sorted((ROOT/'out/local-builds').glob('*-'+mode+'/metadata.json'),reverse=True)
            if read(p).get('artifact',{}).get('sha256')==digest)
        meta=read(metadata);assert meta['status']=='success'
        assert all(sha(Path(x['path']))==x['sha256'] for x in meta['sources'])
        with zipfile.ZipFile(jar) as z:
            assert z.testzip() is None
            for p in (ROOT/'src/main/resources/assets/vangogh').rglob('*'):
                if p.is_file():assert z.read(p.relative_to(ROOT/'src/main/resources').as_posix())==p.read_bytes()
        put(jar,'候选包/'+name);put(jar.with_suffix('.jar.sha256'),'候选包/'+name+'.sha256')
        put(metadata,'验证/'+mode+'-build.json')
        artifacts[mode]={'file':'候选包/'+name,'bytes':jar.stat().st_size,'sha256':digest}
    assert artifacts['full']['sha256']==plan['fullJar']['sha256']==diff['candidateSha256']
    for pattern in ['*.mp4','before-*.png','after-*.png','ground-*.png']:
        for p in (OUT/'visual').glob(pattern):put(p,'预览/'+p.name)
    for p in (OUT/'visual/workbench').iterdir():
        if p.is_file():put(p,'工作台/'+p.name)
    for name in ['qa-inputs.json','final-inputs.json','geometry-check.log','refinement-check.log','terrain-check.log','material-check.log',
        'gpu-check.json','workbench-check.json','motion-check.json','artifact-diff.json','native-videos.json',
        'native-motion-videos.json','visual-inspection.json','atlas-import.json','formal-before.json','formal-after.json','formal-comparison.json']:
        put(OUT/name,'验证/'+name)
    for name in ['run-result.json','prepare-plan.json','probe-result.json','probe-events.log','frames.csv',
        'runtime-before.json','runtime-after.json','minecraft-latest.log']:
        put(OUT/'native'/name,'验证/Forge/'+name)
    put(OUT/'native-first/run-result.json','验证/首轮原生采样/run-result.json')
    for p in (OUT/'generation').rglob('*'):
        if p.is_file():put(p,'素材生成/'+p.relative_to(OUT/'generation').as_posix())
    for p in audit['inspectedFiles']:
        source=ROOT/p['path'];assert sha(source)==p['sha256']
        if 'native' in source.parts:put(source,'预览/原生验收帧/'+source.name)
    put(ROOT.parents[1]/'文档/任务提示词/星夜画师-梵高技能特效提示词.md','原始视觉规范.md')
    info={'artifacts':artifacts,'baseSha256':diff['previousSha256'],'deployed':False,'pushed':False,'newSnapshots':0,
        'directImageInspection':True,'userArtApproved':False,'nativePassed':True,'nativeRestored':True,
        'formalFilesUnchanged':unchanged,'formalFilesTotal':len(before),'formalConfigDifferences':differences,
        'allFormalModsAndOptionsUnchanged':True,'formalConfigWrittenByResumedTask':False,'commonClassesByteIdentical':diff['commonClassesChecked'],
        'imageGenerationDuringResumedTurn':False,'reusedSavedGeneratedVillageAsset':True}
    write(DELIVERY/'候选信息.json',info)
    artifact_text='\n'.join('- **'+('完整职业包' if mode=='full' else '独立演示包')+'**：['+a['file']+']('+a['file']+')，'
        +f"{a['bytes']:,}"+' 字节；SHA-256 `'+a['sha256']+'`。' for mode,a in artifacts.items())
    p=native['probe']
    runtime=f"最终固定 full 原生 Forge 验证 {p['frames']:,} 帧，领域有效 {p['activeFrames']:,} 帧、打击 {p['combatFrames']} 帧，GL 错误 {p['glErrorFrames']}。真实采样器核对为 GL_LINEAR_MIPMAP_LINEAR / GL_LINEAR，最高 mip 层级 3，第三层宽 256px。移动专项保存 {p['materialMotionCaptures']} 个实际游戏帧，截图队列拒收写入尝试 {p['materialMotionDropped']} 次，后台写入正常收尾。真实地形贴地点 {p['terrainGroundSamples']:,} 个，错面/悬空 {p['terrainInvalidGround']}；跳跃画布最大高度误差 {p['terrainAnchorMaxError']}。领域、打击和服务端清理、正常保存退出、exitCode=0 和受管目录恢复均通过；全部正式 mods 及 options 与旧基线一致，{len(before)} 个受查文件中 {unchanged} 个一致，新增测试快照 0。"
    text=(ROOT/'docs/starry-night-vfx/material-delivery.md').read_text('utf-8').replace('@@ARTIFACTS@@',artifact_text).replace('@@RUNTIME@@',runtime)
    (DELIVERY/'README.md').write_text(text,'utf-8');(ROOT/'docs/starry-night-vfx/material-verified.md').write_text(text,'utf-8')
    (DELIVERY/'启动工作台.ps1').write_text("Set-Location -LiteralPath $PSScriptRoot\nWrite-Host '打开 http://127.0.0.1:8780/'\npython -m http.server 8780 --bind 127.0.0.1 --directory '工作台'\n",'utf-8-sig')
    with zipfile.ZipFile(DELIVERY/'源码与工具.zip','w',zipfile.ZIP_DEFLATED) as z:
        for folder in ['src','tools','docs']:
            for p in (ROOT/folder).rglob('*'):
                if p.is_file() and '__pycache__' not in p.parts:z.write(p,p.relative_to(ROOT).as_posix())
        z.write(ROOT/'README.md','README.md')
    write(DELIVERY/'manifest.json',{'files':[{'path':p.relative_to(DELIVERY).as_posix(),'bytes':p.stat().st_size,'sha256':sha(p)}
        for p in sorted(DELIVERY.rglob('*')) if p.is_file() and p.name!='manifest.json']})
    print(json.dumps(info,ensure_ascii=False,indent=2))

if __name__=='__main__':main()
