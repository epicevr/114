"""Freeze the exact tested portrait candidate, generated originals and review evidence."""
from pathlib import Path
import hashlib,json,shutil,subprocess,zipfile

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/naiwa-easter'
DELIVERY=ROOT.parents[1]/'交付/星夜画师-奶娃油画彩蛋与测试指令-20261207'
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def read(p):return json.loads(p.read_text('utf-8'))
def write(p,v):p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n','utf-8')
def put(source,name):
    target=DELIVERY/name;target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(source,target)
def main():
    full=ROOT/'dist/vangogh-0.1.0.jar';native=read(OUT/'native/run-result.json');probe=native['probe']
    assert native['passed'] and native['restored'] and native['exitCode']==0
    assert probe['easterPassed'] and probe['easterCommandsPassed'] and probe['glErrorFrames']==0
    assert sha(full)==read(OUT/'native/prepare-plan.json')['fullJar']['sha256']==read(OUT/'gpu-check.json')['fullSha256']
    formal=ROOT.parents[2]
    files=[p for f in ['mods','config'] for p in (formal/f).rglob('*') if p.is_file()]+[formal/'options.txt']
    after={p.relative_to(formal).as_posix():sha(p) for p in files if p.is_file()}
    assert read(OUT/'formal-before.json')==after
    write(OUT/'formal-after.json',after)
    with zipfile.ZipFile(OUT/'baseline.jar') as a,zipfile.ZipFile(full) as b:
        an,bn=set(a.namelist()),set(b.namelist());changed=sorted(n for n in an&bn if a.read(n)!=b.read(n))
        assert not an-bn
        debugOnly=['CastIdentity','GroundCache','SavedState','Tombstone']
        for name in debugOnly:
            cls='com.immortaladdon.vangogh.client.vfx.StarryRenderer$'+name
            outputs=[subprocess.run(['D:/java17/bin/javap.exe','-c','-p','-s','-constants','-classpath',str(jar),cls],capture_output=True,check=True).stdout for jar in [OUT/'baseline.jar',full]]
            assert outputs[0]==outputs[1],('Unexpected nested bytecode change',name)
        expected={'META-INF/starry-vfx-build.json','assets/vangogh/shaders/core/starry_canvas.fsh',
                  'com/immortaladdon/vangogh/VgDomain.class','com/immortaladdon/vangogh/VgDomain$Dom.class',
                  'com/immortaladdon/vangogh/DomainPaintNetwork.class','com/immortaladdon/vangogh/DomainPaintNetwork$Packet.class',
                  'com/immortaladdon/vangogh/DomainPaintNetwork$ClientReceiver.class',
                  'com/immortaladdon/vangogh/client/vfx/StarryDomainCanvas.class',
                  'com/immortaladdon/vangogh/client/vfx/StarryRenderer.class','com/immortaladdon/vangogh/client/vfx/StarryRenderer$Instance.class'}
        expected|={'com/immortaladdon/vangogh/client/vfx/StarryRenderer$'+n+'.class' for n in debugOnly}
        assert set(changed)==expected,changed
        assert set(bn-an)=={'com/immortaladdon/vangogh/vfx/EasterPortrait.class','assets/vangogh/textures/vfx/easter/naiwa_night.png','assets/vangogh/textures/vfx/easter/naiwa_day.png'}
        diff={'baselineSha256':sha(OUT/'baseline.jar'),'fullSha256':sha(full),'changed':changed,'added':sorted(bn-an),'removed':[],
              'unchanged':len(an&bn)-len(changed),'formalFilesUnchanged':len(after),'nestedClassesWithSameJavapInstructions':debugOnly}
        write(OUT/'artifact-diff.json',diff)
    artifacts={}
    for mode,name in [('full','vangogh-0.1.0.jar'),('lab','vangogh-starry-vfx-lab-0.1.0.jar')]:
        jar=ROOT/'dist'/name;digest=sha(jar)
        metadata=next(p for p in sorted((ROOT/'out/local-builds').glob('*-'+mode+'/metadata.json'),reverse=True) if read(p).get('artifact',{}).get('sha256')==digest)
        meta=read(metadata);assert all(sha(Path(x['path']))==x['sha256'] for x in meta['sources'])
        with zipfile.ZipFile(jar) as z:
            assert z.testzip() is None
            for p in (ROOT/'src/main/resources/assets/vangogh').rglob('*'):
                if p.is_file():assert z.read(p.relative_to(ROOT/'src/main/resources').as_posix())==p.read_bytes()
        put(jar,'候选包/'+name);put(jar.with_suffix('.jar.sha256'),'候选包/'+name+'.sha256');put(metadata,'验证/'+mode+'-build.json')
        artifacts[mode]={'path':'候选包/'+name,'bytes':jar.stat().st_size,'sha256':digest}
    for name in ['naiwa_night','naiwa_day']:
        p=ROOT/'src/main/resources/assets/vangogh/textures/vfx/easter'/f'{name}.png'
        assert read(OUT/'generation'/f'{name}.json')['sha256']==sha(p)
        put(p,'生成素材/'+p.name)
    for p in (OUT/'generation').glob('*.json'):put(p,'生成记录/'+p.name)
    for name,ref in [('夜晚站姿','5172fcd6-aaac-49be-967b-b1fbd4027c99'),('白天大笑','405bec8a-6a0c-4ce9-9e64-c0b62f3259e2')]:
        put(Path('C:/Windows/Temp')/('codex-clipboard-'+ref+'.png'),'参考图/'+name+'.png')
    for p in (OUT/'visual').glob('*'):
        if p.is_file():put(p,'预览/生产Shader/'+p.name)
    for stage,name in [(1,'白天-蓝域'),(2,'夜晚-蓝域'),(3,'白天-黄域'),(4,'夜晚-黄域')]:
        put(OUT/'native/captures'/f'stage{stage}-t296.png','预览/原生游戏/'+name+'.png')
    inspected=[ROOT/'src/main/resources/assets/vangogh/textures/vfx/easter'/f'{n}.png' for n in ['naiwa_night','naiwa_day']]
    inspected+=[OUT/'visual/blue-night.png',OUT/'visual/yellow-day.png']
    inspected+=[OUT/'native/captures'/f'stage{s}-t296.png' for s in range(1,5)]
    audit={'directImageInspection':True,'finalCandidateInspected':True,'review':['generated poses and oil-paint texture','upright portrait orientation after vertical-coordinate correction','circular edge with full body inside overhead opening','both variants visible in both blue/yellow domains'],
           'inspectedFiles':[{'path':p.relative_to(ROOT).as_posix(),'sha256':sha(p)} for p in inspected]}
    write(OUT/'visual-inspection.json',audit)
    for name in ['artifact-diff.json','formal-before.json','formal-after.json','gpu-check.json','easter-check.log','test-javac.log','visual-inspection.json']:
        put(OUT/name,'验证/'+name)
    for p in (OUT/'combat-checks').glob('*'):
        if p.is_file():put(p,'验证/既有封包回归/'+p.name)
    for name in ['run-result.json','prepare-plan.json','probe-result.json','probe-events.log','frames.csv','runtime-before.json','runtime-after.json','minecraft-latest.log']:
        put(OUT/'native'/name,'验证/Forge/'+name)
    put(OUT/'native-intermediate-menu/run-result.json','验证/中间运行-主菜单前停止.json')
    # Preserve the editable final production tree and its existing local build entry.
    for folder in ['src','tools/native-src','tools/starry-night/easter']:
        for p in (ROOT/folder).rglob('*'):
            if p.is_file() and '__pycache__' not in p.parts:put(p,'源码/'+p.relative_to(ROOT).as_posix())
    put(ROOT/'tools/build_local.py','源码/tools/build_local.py')
    put(ROOT/'tools/starry-night/PaintNetworkChecks.java','源码/tools/starry-night/PaintNetworkChecks.java')
    info={'artifacts':artifacts,'deployed':False,'pushed':False,'newSnapshots':0,'nativePassed':True,'nativeRestored':True,
          'formalFilesUnchanged':len(after),'portraitProbability':.1,'selection':'server-world isDay at successful VgDomain.begin; fixed until end',
          'domainPaintProtocol':'2','mainAndStarryVfxProtocol':'1 (byte-identical legacy families)',
          'imageProvider':'CCS 生图 / gpt-image-2.6 / Images API edits','imageRequests':2,'automaticImageRetries':0}
    write(DELIVERY/'候选信息.json',info)
    fullInfo=artifacts['full'];labInfo=artifacts['lab']
    text=f'''# 星夜画师：奶娃油画彩蛋与测试指令

已制作并验证新的 full/lab 候选，未安装到正式 mods，未推送远程。

每次**成功释放星夜画师领域技能**，服务端独立进行一次 10% 抽取；重复施法被拒绝时不抽取。命中后在头顶空洞绘制奶娃油画，随领域渐显、随技能结束淡出。

按**施法时所在世界的昼夜**选图：夜晚用第一张奶娃参考（绿眼站姿），白天用第二张（仰头大笑）。这和颜料决定的蓝色星夜/黄色向日葵形态独立；跨昼夜不改变本次结果。蓝黄形态都能显示两种图片。观察者接收同一结果，刷新和重入不重新抽取。

## 安装用候选

- [完整职业包]({fullInfo['path']})：{fullInfo['bytes']:,} 字节；SHA-256 `{fullInfo['sha256']}`。
- [独立演示包]({labInfo['path']})：{labInfo['bytes']:,} 字节；SHA-256 `{labInfo['sha256']}`。

正常游玩使用完整职业包，替换原 vangogh JAR。独立演示包用于纯特效预览，两者同 modid，不能同时安装。完整职业包仍依赖已有永生核心和真实 immortal_dlc >= 2.7.0。本次交付保留上一轮连续天幕、地形覆盖与网格边缘修复。

新增图片状态使 `vangogh:domain_paint` 协议由 1 升为 2，**联机客户端和服务端需同步更新**；原 main/starry_vfx 协议 1 的七个类逐字节保持。该视觉通道仍允许缺省，已声明旧版通道的连接不能把新封包按旧版解码。

## 测试指令

进入世界后执行，无需先转职；它们是客户端视觉预览，不造成伤害或消耗颜料，也不改变世界时间。

| 指令 | 用途 |
| --- | --- |
| `/starryvfx easter night` | 强制显示绿眼站姿油画，配蓝色领域 |
| `/starryvfx easter day` | 强制显示大笑油画，配黄色领域 |
| `/starryvfx stop` | 淡出并结束预览 |
| `/starryvfx quality low` / `/starryvfx quality standard` | 切换预览画质 |

输入后抬头看天顶，约 2.7 秒开始显现、4.5 秒完全展开。图片以输入指令时的朝向摆正；转身后会从另一方向观看。预览最长 60 秒，可以手动停止。强制预览不经过概率抽取，真实技能仍是每次 10%。

## 预览与素材

| 夜晚站姿 | 白天大笑 |
| --- | --- |
| [原生蓝域截图](预览/原生游戏/夜晚-蓝域.png) | [原生黄域截图](预览/原生游戏/白天-黄域.png) |
| [生成油画原图](生成素材/naiwa_night.png) | [生成油画原图](生成素材/naiwa_day.png) |
| [生产 Shader 渐显录像](预览/生产Shader/night-reveal.mp4) | [生产 Shader 渐显录像](预览/生产Shader/day-reveal.mp4) |

图片由本机 CCS「生图」供应商的 Images API `/images/edits` 实际生成，模型 `gpt-image-2.6`，各一请求、自动重试 0 次，未传 quality。两张参考图分别上传用于保持角色和姿态。原图完整保留，圆形裁切和边缘渐隐由生产 Shader 完成。实际返回尺寸为夜图 1024×1024、日图 1254×1254；未把请求尺寸当成实际输出尺寸。完整提示词和不含密钥的提交记录见[生成记录](生成记录/prompts.json)。

## 验证与范围

Java17/SRG 的 full/lab 编译与 JAR 资源校验通过；本工程使用既有本地构建器，没有 Gradle 工程。新增 1,659 项概率/真实封包检查和既有 1,691 项封包/客户端隔离回归通过。24 种昼夜/蓝黄/天赋/停止组合完整往返，截断与非法图片值拒绝。固定种子 200,000 次抽样触发 20,019 次；概率实现是一次 nextInt(10)，统计数字仅为独立抽样审计。

生产 GLSL 完成四个图片/领域配色组合、162 帧渐显录像，检查无矩形角、平视不出现图片、未显现时与普通天幕一致、深度不变。初次读图发现纵向倒置，已修正并用最终固定候选重新检查。原生实机帧已经直接查看，未把数值测试等同于用户的美术验收。

最终固定 full 原生 Forge 运行 {probe['frames']:,} 帧、领域有效 {probe['activeFrames']:,} 帧、打击 {probe['combatFrames']} 帧，GL 错误 0。四阶段客户端图片状态共 {sum(probe['easterClientSamples'])} 次采样一致，旧通道心跳四组均未重置；真实命令分发器执行 night/day/stop 并检查了对应预览与停止状态。为确保每态图片都可见，独立测试 mod 在正常施法后注入覆盖结果；四次自然抽取本身均为 0，**不能称作实机自然命中率验证**。概率由上述生产选择器及抽样检查验证。

画布深度 {probe['canvasStageObservations']} 次抽样和四次整屏审计一致，实体可见 {probe['canvasEntityVisibleSamples']}/{probe['canvasEntitySamples']}；真实地面 {probe['terrainGroundSamples']:,} 个样本无错面，跳跃锚点误差 0。正常保存退出 exitCode=0，受管目录恢复。正式 mods/config/options 共 {len(after)} 个文件与任务开始时相同，正式存档未打开，新增测试快照 0。

首轮原生准备停在 Forge 可继续警告页，因同时发现预览坐标倒置，主动在进入世界前停止，exit0 且环境恢复；保留为中间未通过记录。最终候选通过的是之后重新执行的完整流程。

此次保留 Oculus loader、关闭 shader pack。远程多人、开启第三方光影以及全部多领域叠加未实测；正常领域结束与本地命令已验。固定候选、全部生产源码、原生测试扩展和生成脚本均附在交付中。
'''
    (DELIVERY/'README.md').write_text(text,'utf-8')
    print(json.dumps(info,ensure_ascii=False,indent=2));print('DELIVERY',DELIVERY)

if __name__=='__main__':main()
