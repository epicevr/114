"""Freeze the inspected enclosure candidate and its exact native/GPU evidence."""
from pathlib import Path
import hashlib,json,shutil,zipfile

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-enclosure-fix'
DELIVERY=ROOT.parents[1]/'交付/星夜画师-连续天幕与领域遮挡修复-20261207'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
read=lambda p:json.loads(p.read_text('utf-8'))
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n','utf-8')
def put(p,name):
    target=DELIVERY/name;target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,target)

def main():
    native=read(OUT/'native/run-result.json');probe=native['probe'];plan=read(OUT/'native/prepare-plan.json')
    assert native['passed'] and native['restored'] and native['exitCode']==0
    assert probe['enclosurePassed'] and probe['canvasFullDepthAudits']==4 and probe['canvasFullDepthMutationFrames']==0
    assert probe['canvasEntityVisibleSamples']>10 and probe['canvasEntityFixtureRemoved']
    assert read(OUT/'flat-export-identity.json')['passed']
    assert (OUT/'landscape-edge-check.log').read_text('utf-8').startswith('PASS landscape topology cases=72 ')
    assert read(OUT/'native-videos.json')['runResultSha256']==sha(OUT/'native/run-result.json')
    assert read(OUT/'canvas-check.json')['passed'] and read(OUT/'workbench-check.json')['passed']
    assert read(OUT/'canvas-check.json')['productionShaderSha256']==sha(ROOT/'src/main/resources/assets/vangogh/shaders/core/starry_canvas.fsh')
    gpu=read(OUT/'gpu-check.json');assert all(x['frames']==341 for x in gpu['states'].values())
    for name,digest in read(OUT/'qa-inputs.json')['sourceHashes'].items():assert sha(ROOT/name)==digest,name
    audit=read(OUT/'visual-inspection.json');assert audit['directImageInspection'] and audit['finalCandidateInspected']
    for item in audit['inspectedFiles']:assert sha(ROOT/item['path'])==item['sha256']
    formal=ROOT.parents[2];before={k.replace('\\','/'):v for k,v in read(OUT/'formal-before.json').items()}
    files=[p for f in ['mods','config'] for p in (formal/f).rglob('*') if p.is_file()]+[formal/'options.txt']
    after={p.relative_to(formal).as_posix():sha(p) for p in files if p.is_file()}
    assert before==after,'Formal files changed; preserve the current state and explain the differences'
    write(OUT/'formal-after.json',after)
    write(OUT/'formal-comparison.json',{'total':len(before),'unchanged':len(before),'changed':[]})
    full=ROOT/'dist/vangogh-0.1.0.jar'
    with zipfile.ZipFile(OUT/'baseline/full.jar') as a,zipfile.ZipFile(full) as b:
        an,bn=set(a.namelist()),set(b.namelist());changed=sorted(n for n in an&bn if a.read(n)!=b.read(n))
        common=[n for n in an if n.startswith('com/immortaladdon/vangogh/') and '/client/' not in n and '/vfx/' not in n and n.endswith('.class')]
        assert all(a.read(n)==b.read(n) for n in common)
        assert a.read('com/immortaladdon/vangogh/vfx/PaintCombatScene.class')==b.read('com/immortaladdon/vangogh/vfx/PaintCombatScene.class')
        assert all(a.read(n)==b.read(n) for n in an if n.startswith('assets/'))
        diff={'previousSha256':sha(OUT/'baseline/full.jar'),'candidateSha256':sha(full),'changed':changed,'added':sorted(bn-an),
              'removed':sorted(an-bn),'unchanged':len(an&bn)-len(changed),'commonClassesChecked':len(common),
              'allCommonClassesIdentical':True,'existingAssetsIdentical':True,'combatSceneUnchanged':True}
        assert not diff['removed'];write(OUT/'artifact-diff.json',diff)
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
        put(jar,'候选包/'+name);put(jar.with_suffix('.jar.sha256'),'候选包/'+name+'.sha256');put(metadata,'验证/'+mode+'-build.json')
        artifacts[mode]={'file':'候选包/'+name,'bytes':jar.stat().st_size,'sha256':digest}
    assert artifacts['full']['sha256']==plan['fullJar']['sha256']
    for p in (OUT/'visual').glob('*.mp4'):put(p,'预览/'+p.name)
    for p in (OUT/'visual/workbench').iterdir():
        if p.is_file():put(p,'工作台/'+p.name)
    for item in audit['inspectedFiles']:
        source=ROOT/item['path']
        if 'native' in source.parts:put(source,'预览/原生验收帧/'+source.name)
        elif 'visual' in source.parts:put(source,'预览/'+source.name)
        elif 'edge-diagnostic' in source.parts:put(source,'预览/缺口专项/'+source.name)
    finalFiles=[p for folder in ['src','tools/native-src','tools/starry-night/enclosure'] for p in (ROOT/folder).rglob('*')
                if p.is_file() and '__pycache__' not in p.parts]
    write(OUT/'final-inputs.json',{'sha256':{p.relative_to(ROOT).as_posix():sha(p) for p in finalFiles}})
    for name in ['qa-inputs.json','final-inputs.json','geometry-check.log','refinement-check.log','terrain-check.log','material-check.log','landscape-edge-check.log',
                 'gpu-check.json','workbench-check.json','canvas-check.json','artifact-diff.json','native-videos.json',
                 'visual-inspection.json','flat-export-identity.json','formal-before.json','formal-after.json','formal-comparison.json']:
        put(OUT/name,'验证/'+name)
    for name in ['run-result.json','prepare-plan.json','probe-result.json','probe-events.log','frames.csv',
                 'runtime-before.json','runtime-after.json','minecraft-latest.log']:
        put(OUT/'native'/name,'验证/Forge/'+name)
    put(OUT/'native-first/run-result.json','验证/首轮/run-result.json')
    put(OUT/'native-before-landscape-edge/run-result.json','验证/地形边界渐隐前/run-result.json')
    put(OUT/'native-before-cell-feather/run-result.json','验证/局部采样渐隐/run-result.json')
    put(OUT/'native-audit-window-miss/run-result.json','验证/整屏深度漏采/run-result.json')
    put(OUT/'native-before-tip-fix/run-result.json','验证/中间实体检测失败/run-result.json')
    put(ROOT.parents[1]/'文档/任务提示词/星夜画师-梵高技能特效提示词.md','原始视觉规范.md')
    info={'artifacts':artifacts,'baseSha256':diff['previousSha256'],'deployed':False,'pushed':False,'newSnapshots':0,
          'directImageInspection':True,'userArtApproved':False,'nativePassed':True,'nativeRestored':True,
          'formalFilesUnchanged':len(before),'commonClassesByteIdentical':len(common),'imageGenerationDuringTurn':False}
    write(DELIVERY/'候选信息.json',info)
    artifactText='\n'.join('- **'+('完整职业包' if mode=='full' else '独立演示包')+'**：['+a['file']+']('+a['file']+')，'
                           +f"{a['bytes']:,}"+' 字节；SHA-256 `'+a['sha256']+'`。' for mode,a in artifacts.items())
    runtime=(f"最终固定 full 原生 Forge 运行 {probe['frames']:,} 帧，其中领域有效 {probe['activeFrames']:,} 帧、打击 {probe['combatFrames']} 帧，GL 错误 {probe['glErrorFrames']}。"
             f"画布合成抽样 {probe['canvasStageObservations']} 次，深度变化 {probe['canvasDepthMutationFrames']} 次；四阶段整屏深度前后逐值一致。"
             f"领域内实体深度样本 {probe['canvasEntityVisibleSamples']}/{probe['canvasEntitySamples']} 确认可见；临时实体已移除。"
             f"真实地面 {probe['terrainGroundSamples']:,} 个抽样点无悬空/错面，跳跃锚点最大误差 {probe['terrainAnchorMaxError']}。"
             "四态清理、画布纹理释放、服务端停止、正常保存退出 exitCode=0 和隔离受管目录恢复均通过。")
    text=(ROOT/'docs/starry-night-vfx/enclosure-delivery.md').read_text('utf-8').replace('@@ARTIFACTS@@',artifactText).replace('@@RUNTIME@@',runtime)
    (DELIVERY/'README.md').write_text(text,'utf-8');(ROOT/'docs/starry-night-vfx/enclosure-verified.md').write_text(text,'utf-8')
    (DELIVERY/'启动工作台.ps1').write_text("Set-Location -LiteralPath $PSScriptRoot\nWrite-Host '打开 http://127.0.0.1:8781/'\npython -m http.server 8781 --bind 127.0.0.1 --directory '工作台'\n",'utf-8-sig')
    with zipfile.ZipFile(DELIVERY/'源码与工具.zip','w',zipfile.ZIP_DEFLATED) as z:
        for folder in ['src','tools','docs']:
            for p in (ROOT/folder).rglob('*'):
                if p.is_file() and '__pycache__' not in p.parts:z.write(p,p.relative_to(ROOT).as_posix())
        for name in ['README.md','build.sh','selftest.ps1']:z.write(ROOT/name,name)
    write(DELIVERY/'manifest.json',{'files':[{'path':p.relative_to(DELIVERY).as_posix(),'bytes':p.stat().st_size,'sha256':sha(p)}
          for p in sorted(DELIVERY.rglob('*')) if p.is_file() and p.name!='manifest.json']})
    print(json.dumps(info,ensure_ascii=False,indent=2))

if __name__=='__main__':main()
