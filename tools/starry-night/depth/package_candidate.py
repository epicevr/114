"""Freeze only this verified depth/coverage refinement; previous accepted delivery stays intact."""
from pathlib import Path
import hashlib,json,shutil,zipfile
ROOT=Path(__file__).resolve().parents[3];OUT=ROOT/'out/starry-depth';DELIVERY=ROOT.parents[1]/'交付/星夜画师-全周覆盖与纵深精修-20261207'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
read=lambda p:json.loads(p.read_text('utf-8'))
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n','utf-8')
def put(p,name):
 target=DELIVERY/name;target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,target)
def main():
 native=read(OUT/'native/run-result.json');plan=read(OUT/'native/prepare-plan.json');diff=read(OUT/'artifact-diff.json');inputs=read(OUT/'qa-inputs.json')
 assert native['passed'] and native['restored'] and native['exitCode']==0
 assert all(native['probe']['zenithStage'+str(i)] for i in range(1,5))
 assert read(OUT/'coverage-check.json')['passed'] and read(OUT/'orbit-check.json')['passed'] and read(OUT/'workbench-check.json')['passed']
 assert all(sha(ROOT/p)==h for p,h in inputs['sourceHashes'].items())
 assert diff['allCommonClassesIdentical'] and diff['allArtAssetsUnchanged'] and diff['combatSceneUnchanged']
 formal=ROOT.parents[2];before=read(OUT/'formal-before.json');files=[p for d in ['mods','config'] for p in (formal/d).rglob('*') if p.is_file()]+[formal/'options.txt'];after={str(p.relative_to(formal)):sha(p) for p in files if p.is_file()}
 write(OUT/'formal-after.json',after);assert after==before
 DELIVERY.mkdir(parents=True,exist_ok=True);artifacts={}
 for mode,name in [('full','vangogh-0.1.0.jar'),('lab','vangogh-starry-vfx-lab-0.1.0.jar')]:
  jar=ROOT/'dist'/name;digest=sha(jar)
  metadata=next(p for p in sorted((ROOT/'out/local-builds').glob('*-'+mode+'/metadata.json'),reverse=True) if read(p).get('artifact',{}).get('sha256')==digest)
  meta=read(metadata);assert meta['status']=='success' and all(sha(Path(x['path']))==x['sha256'] for x in meta['sources'])
  put(jar,'候选包/'+name);put(jar.with_suffix('.jar.sha256'),'候选包/'+name+'.sha256');put(metadata,'验证/'+mode+'-build.json')
  artifacts[mode]={'file':'候选包/'+name,'bytes':jar.stat().st_size,'sha256':digest}
 assert artifacts['full']['sha256']==plan['fullJar']['sha256']==diff['candidateSha256']
 for p in (OUT/'visual').glob('*.mp4'):put(p,'预览/'+p.name)
 for p in (OUT/'visual/workbench').iterdir():
  if p.is_file():put(p,'工作台/'+p.name)
 for name in ['baseline.json','final-inputs.json','qa-inputs.json','geometry-check.log','refinement-check.log','gpu-check.json','coverage-check.json','orbit-check.json','workbench-check.json','artifact-diff.json','native-videos.json','formal-before.json','formal-after.json','export-recovery.txt']:
  put(OUT/name,'验证/'+name)
 for name in ['run-result.json','prepare-plan.json','probe-result.json','probe-events.log','frames.csv','runtime-before.json','runtime-after.json','minecraft-latest.log']:
  put(OUT/'native'/name,'验证/Forge/'+name)
 put(ROOT.parents[1]/'文档/任务提示词/星夜画师-梵高技能特效提示词.md','原始视觉规范.md')
 info={'artifacts':artifacts,'acceptedBaseSha256':diff['previousSha256'],'baseArtAcceptedByUser':True,'thisRefinementArtApproved':False,'deployed':False,'pushed':False,'imagesRegenerated':False,'newSnapshots':0,'directImageInspection':False,'nativePassed':True,'nativeRestored':True,'formalFilesUnchanged':len(before),'commonClassesByteIdentical':diff['commonClassesChecked']};write(DELIVERY/'候选信息.json',info)
 artifact_text='\n'.join('- **'+('完整职业包' if mode=='full' else '独立演示包')+'**：['+a['file']+']('+a['file']+')，'+f"{a['bytes']:,}"+' 字节；SHA-256：`'+a['sha256']+'`。' for mode,a in artifacts.items())
 probe=native['probe'];runtime=f"本轮固定 full 实际 Forge 验证记录 {probe['frames']:,} 帧，其中领域有效 {probe['activeFrames']:,} 帧、打击 {probe['combatFrames']} 帧；领域峰 {probe['peakVertices']:,} 顶点，GL 错误 {probe['glErrorFrames']}。蓝黄标准/低配均完成转身一周和抬头85°。客户端、服务端领域与打击清理通过，集成服务器正常保存退出，exitCode=0，受管 mods/config/defaultconfigs/options 完全恢复。正式 {len(before)} 文件哈希未变，新增测试快照0。"
 text=(ROOT/'docs/starry-night-vfx/depth-delivery.md').read_text('utf-8').replace('@@ARTIFACTS@@',artifact_text).replace('@@RUNTIME@@',runtime)
 (DELIVERY/'README.md').write_text(text,'utf-8');(ROOT/'docs/starry-night-vfx/depth-verified.md').write_text(text,'utf-8')
 with zipfile.ZipFile(DELIVERY/'源码与工具.zip','w',zipfile.ZIP_DEFLATED) as z:
  for folder in ['src','tools','docs']:
   for p in (ROOT/folder).rglob('*'):
    if p.is_file() and '__pycache__' not in p.parts:z.write(p,p.relative_to(ROOT).as_posix())
  z.write(ROOT/'README.md','README.md')
 write(DELIVERY/'manifest.json',{'files':[{'path':p.relative_to(DELIVERY).as_posix(),'bytes':p.stat().st_size,'sha256':sha(p)} for p in sorted(DELIVERY.rglob('*')) if p.is_file() and p.name!='manifest.json']})
 print(json.dumps(info,ensure_ascii=False,indent=2))
if __name__=='__main__':main()
