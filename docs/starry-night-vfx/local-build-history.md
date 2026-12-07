> 历史记录：下文描述对应制作阶段；当前功能与验证以 [当前说明](README.md) 为准。

# 本机 Java17 / Forge 47.4.23 构建

`tools/build_local.py` 使用 `D:/java17/bin/javac.exe` 编译真实 SRG 源码，并用 Python 标准 ZIP 工具生成 JAR。无需 Gradle，不下载依赖，不修改游戏实例，不启动 Minecraft，不创建测试快照。`out/local-builds/<时间>-<模式>/metadata.json` 是每次尝试的输入、源码哈希、classpath、编译结果和成品哈希记录；同目录有 `build.log`、`javac.log`、`javac.args`。

从本工程根目录执行：

```powershell
python tools/build_local.py --mode lab
python tools/build_local.py --mode full
python tools/build_local.py --mode full --compile-only
python tools/build_local.py --mode full --framework 'D:/path/to/real/immortal-dlc-framework.jar'
```

`--java-home`、`--libraries`、`--version-json`、`--core` 均可显式覆盖。完整模式缺少真实框架、框架版本不足或未包含源码导入的 API class 时立即失败，不生成任何框架 stub。`--compile-only` 只验证源码，不创建或覆盖 `dist`。失败尝试保留自己独立的元数据；已有 `dist` 文件可能来自之前的成功尝试，须按成功元数据中的 SHA-256 选包，不能把旧文件当作失败尝试的新产物。

## 两种产物的边界

| 模式 | 产物 | 编译范围 | 运行依赖 |
|---|---|---|---|
| lab | `dist/vangogh-starry-vfx-lab-0.1.0.jar` | `StarryScene`、`client/vfx/*.java`、`StarrySoundEngineMixin`、独立 `@Mod` 入口 | Forge 47.4.23 / Minecraft 1.20.1 |
| full | `dist/vangogh-0.1.0.jar` | 全部 `src/main/java` | 原职业包声明的 Minecraft、Forge、immortal、immortal_dlc ≥2.7.0 |

lab 共享 `assets/vangogh`，使用专用 `META-INF/mods.toml` 与 `vgstarrylab.mixins.json`。它不打包原职业注册、网络和 HUD，也不包含外部框架或核心。两种包都使用 `modid=vangogh`，**不得同时安装**。lab 的自动事件订阅与真实职业包使用同一套 VFX 源码，`MixinConfigs` 清单指向 lab 专用配置；声音 Mixin 只出现在 `client` 数组。

打包前检查 256×256 `brush_atlas.png`、`sounds.json`、八段真实 Ogg 容器与声音 Mixin client 登记。所有 class 核对 major version 61。源码在编译期间若发生变化，构建失败并要求重新构建。ZIP 条目时间固定，相同源码、资源和依赖产生可复现的 JAR。每个成功产物旁写 `.jar.sha256`。

## 已核对的本机输入

- Java：`D:/java17/bin/javac.exe`，实际输出 `javac 17.0.1`。
- Minecraft SRG：`D:/mc/.minecraft/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar`。
- Forge：同 libraries 下 `net/minecraftforge/forge/1.20.1-47.4.23/forge-1.20.1-47.4.23-universal.jar`；额外明确加入相同版本的 fmlcore、fmlloader、javafmllanguage、lowcodelanguage、mclanguage 和 JSR305。其余依赖从本实例版本 JSON 按 Windows rules 读取，不把整个 libraries 树的其他 Minecraft/Forge 版本加入 classpath。
- 核心：本工作区 `mods/immortal-公测V1.3-hotfix1.jar`，真实 SHA-256 记录在 full 元数据中。
- **已找到真实外部框架**：`D:/mc/.minecraft/versions/1.3/.minecraft/versions/1.3/mods/immortal-dlc-framework.jar`。2026-12-07 实测 `immortal_dlc 2.7.2`，411,629 字节，SHA-256 `ce043716b6d0af86272ed89c4b191297a700ac6ccfcb80e509f2998c834a1ff6`，含 `com/immortaldlc/api/DlcApi.class` 及全部 13 个源码导入 API。只读取此 JAR，不改该复现实例。

本轮在 versions 的 `mods`、`D:/tmp` 和已有 vendor 范围检查了 833 个 JAR，并只读查看 `epicevr` 公开仓库列表；未下载随机 JAR。该真实框架的发现更新了最初“本机尚未定位框架”的状态。`immortaldlc_lib-1.20.1-0.1.2.jar` 使用另一套包路径，不充当本工程框架。

后续准备原生验收时，上述外部 `versions/1.3` 目录已不再存在（本分工未操作该目录）。再次只读检查 versions 下 1,432 个小于 8MB 的 JAR，在 `工作区/开发/序衡-雷狱星枢救赎兼容工程/build/release-review-045/framework-fixture/immortal-dlc-framework.jar` 找到 **411,629 字节、相同 SHA-256** 的真实框架副本。虽然父目录名为 fixture，该文件逐字节与先前真实输入一致，263 条目，含完整真实实现；未生成 stub。默认构建在原路径不存在时只接受该固定哈希副本；其他框架版本须显式 `--framework`。原生启动器也核对它与固定生产包构建时的框架哈希一致。

`javac` 的 `@argfile` 在 ASCII 临时目录 `D:/tmp/vangogh-javac-*` 中以 UTF-8 写入，通过 `-J-Dfile.encoding=UTF-8` 在解析前指定编码；源码显式 `-encoding UTF-8`。中文源码、核心、输出路径已用真实编译验证。工具 stdout/stderr 设 UTF-8，避免 PowerShell 管道中的中文路径乱码。

## 编译证据与运行边界

2026-12-07 已实际完成 lab 6 个源码、full 22 个源码的 Java17 编译。完整模式实际使用 2.7.2 框架，不使用临时 API 夹具。显式指定 `D:/tmp/missing-starry-framework.jar` 的失败路径已验证；`--compile-only` 成功路径已验证。构建时只有 renderer 的弃用 API 提示，无编译错误。

最后交付以主代理完成 atlas、声音登记及集成修改后重新构建的成功元数据为准。编译和 JAR 完整性不等于客户端场景、混音、多人同步或 Oculus 兼容性已验收；这些证据分别记录。

## 复用已有测试实例

已只读确认既有目录 `D:/mc/.minecraft/versions/永生公测1.3/validation-orderguard-0.3.22-client` 存在，内有 `saves/永生·零` 和 `codex-test.lock`。2026-12-07 09:09 附近核对时没有 java/javaw 进程；对该目录锁和世界 `session.lock` 各做了一次非阻塞首字节锁探测，均可取得并立即释放，未写字节。此结果仅表示当时未占用，真正运行前必须重新排队取得锁并在整个使用期间持有。

`codex-test.lock` 是 0 字节文件，没有 owner 字段；占用状态由 Windows 字节锁决定。`validation-launch.json` 中 `pid=50088`、`name=OrderGuardCheck` 和序衡 0.3.22 是 2026-11-29 历史记录，不能当作当前 owner。`D:/tmp/leihai-motion-native-vanilla-20261129` 已不存在，不应按历史脚本自动新建替代快照。

现有工具可读作实现参考：

- `工作区/tools/run_instance.py` 能解析本机 Forge profile 及 launcher 参数，但默认 `--gameDir` 指正式目录，**不能原样执行来做 lab 验证**。
- `工作区/开发/序衡-雷狱星枢救赎兼容工程/tools/launch_installed_profile_isolated.py` 有 Windows rules、Forge 参数和进程日志实现，但默认创建新快照且绑定序衡，因此**不能原样执行本轮**。
- `工作区/开发/职业DLC主工程/tools/validation/mojian_scabbard/run_client.py` 的 `runtime_lock()` 展示既有 `codex-test.lock` 排队及 `session.lock` 检查；`RuntimeState` 展示临时运行文件暂存、SHA 树记录与 finally 恢复。只借用实现模式，不去归档目录或错误 runtime 开发。

执行方应在拿到现有实例锁之后，记录 mods/config/options 文件树并将原目录完整暂存到本轮证据位置；暂装 lab 的视觉验证组合，使用原 profile 的 libraries/assets/natives，将 `--gameDir` 明确替换为上述既有测试实例，然后只在已有测试世界使用 `/starryvfx play`、`stop`、`quality standard`、`quality low`。世界 `session.lock` 仅检查可用后释放，让 Minecraft 正常取得世界锁；外层 `codex-test.lock` 持续持有。退出后只处理本轮 PID，恢复暂存的运行文件并按 SHA 树复核。不要复制世界，不新增快照，不改正式实例。锁被其他会话占用时排队等待。

以上是构建分工准备时的状态。随后主代理已复用该隔离实例执行标准/低配完整序列，自动绘制判据通过；旧探针退出步骤遗漏关闭连接导致超时，证据保留。修正退出次序后单独执行短蓝域退出专项，正常保存、停止集成服务器、exit0与受管树恢复通过。完整证据、准确边界和固定包哈希见工作区 `交付/星夜画师-星月夜降临特效-20261207/README.md`。未正式部署、提交、推送或新建快照。

## 原生验收探针与准备命令

`tools/starry-night/run_native.py` 默认仅准备，在 `out/starry-overhaul/native` 编译独立 `tools/native-src` 探针、验证生产包 SHA、记录选择的运行依赖与完整命令；不会启动 Java、修改测试实例或复制世界。探针不会混入两个发行 JAR。

```powershell
python tools/starry-night/run_native.py --prepare-only
# 由主代理明确执行以下命令才会暂装测试并启动：
python tools/starry-night/run_native.py --run --deadline 240
```

`--run` 要求当前生产源码和资源与固定 full 包构建记录一致；若其他代理在构建后修改过源码或资源，先冻结并重建生产包。脚本持有既有测试实例的 `codex-test.lock` 至进程退出和恢复完成，先探测世界锁可用；若占用则等待。只在该测试根目录的 mods/config/defaultconfigs/options.txt 和本工程 out 范围移动/删除受管路径，每次递归操作前核对绝对路径和链接。原 mods/config/defaultconfigs/options 完整移动暂存、为运行复制所需配置，退出后恢复并对比完整 SHA 树。异常时先请求正常退出，然后只终止 owned PID；若仍运行则保留备份而不抢先恢复。

运行组合保留测试实例原有辅助模组，去除其旧核心与旧序衡，加入正式 hotfix1 核心、当前序衡 0.4.6、真实框架、固定 full 包和独立 probe。Embeddium、GeckoLib 与 Oculus 1.8.0 保留：真实永生核心强制依赖 Oculus；首次移除它的试运行被 Forge 加载器拒绝，尚未进入世界，该次受管环境已恢复并保存失败证据。修正后只在暂存配置写入 `enableShaders=false` 和空 `shaderPack`，验证无外置光影的实际管线。窗口 1280×720、非全屏、第一人称、空手；通过取消 `RenderGuiOverlayEvent.Pre` 隐藏默认 HUD，同时保留 `RenderGuiEvent.Post`，让真实暗角参与验收。既有 `saves/永生·零` 会在本次测试内正常改动并保存：主世界设晴天6000，高空 y250 放置 41×41 平台，玩家创造模式位于 (0.5,251,0.5)、yaw0、pitch-15。测试专门提供白天背景以检查本地夜色，不会把此世界当作只读。

探针检查真实职业注册及选择，调用 `VgProf.setPigment(0)`、`VgDomain.begin` 触发蓝域和真实网络；标准/低配分别完成 160 tick 入场、idle、转角、移动与 `abort` 退场。每个实际 render 写 `frames.csv`，含真实帧间隔、阶段、age、顶点、粒子、地形采样、氛围和 GL error；0–300tick每四tick及清理节点通过实际 `Screenshot.m_92279_(RenderTarget)` 读取 framebuffer，再以 `NativeImage.m_85066_(Path)` 保存 PNG。自动结果检查资源、实际绘制顶点、idle、GL 错误与最终清理，并正常断开集成服务器保存后退出。每四 tick PNG 不是全帧率录像，逐帧时序证据由 CSV 单独记录。

`probe-result.json`、`probe-events.log`、`frames.csv`、`captures/*.png`、`launch.log`、`minecraft-latest.log`、`runtime-before.json`、`runtime-after.json` 和 `run-result.json` 记录本次结果。`passed` 是探针的自动结构与绘制状态判定；本轮用户禁止直接看图片，最终主观美术质量由用户确认。240 秒达到时先请求探针正常退出，只有无法正常退出才终止本轮进程并标记失败。

本轮全周重构探针在标准/低配持续段完整旋转360度，记录每帧yaw，要求两档age均达到280tick；旧版只验入场的记录不用于声称新版已验收。新证据独立存于out/starry-overhaul。
