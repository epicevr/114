# Java17 / Forge 47.4.23 构建

`tools/build_local.py` 使用真实 Minecraft SRG、Forge、永生核心及 DLC 框架编译源码，通过 Python 标准库生成 JAR。无需 Gradle，不自动下载依赖或启动游戏。

## 准备

- Windows、Python 3.10+、JDK 17。本工作区固定使用 `D:/java17`。
- 已安装的 Minecraft 1.20.1 / Forge 47.4.23，包含该实例的版本 JSON 和 libraries。
- 完整包另需永生公测 1.3-hotfix1 与真实 `immortal_dlc ≥2.7.0` JAR；它们由各自项目提供，不包含在本仓库。
- 构建器使用 ASCII 临时目录 `D:/tmp`；运行前确保该目录存在。

构建器目前针对 Windows：调用 `javac.exe`、用分号拼接 classpath，并按 Windows rules 解析版本 JSON。Linux / macOS 可参考保留的 `build.sh`，但本次未验证这些平台。

## 命令

从仓库根目录执行。对本工作区可使用默认 Java、libraries、版本 JSON 和核心路径，框架推荐显式指定：

```powershell
python tools/build_local.py --mode full --framework 'D:/path/to/immortal-dlc-framework.jar'
python tools/build_local.py --mode lab
python tools/build_local.py --mode full --compile-only --framework 'D:/path/to/immortal-dlc-framework.jar'
```

在其他电脑上，请传入所有本地依赖位置：

```powershell
python tools/build_local.py --mode full `
  --java-home 'D:/java17' `
  --libraries 'D:/Minecraft/libraries' `
  --version-json 'D:/Minecraft/versions/forge-profile/forge-profile.json' `
  --core 'D:/Minecraft/versions/forge-profile/mods/immortal-公测V1.3-hotfix1.jar' `
  --framework 'D:/Minecraft/versions/forge-profile/mods/immortal-dlc-framework.jar'
```

`--mode lab` 仍需 Java、libraries 和版本 JSON，但无需核心与框架。未传 `--framework` 时脚本保留了本机历史位置的回退；其他电脑应显式传参。

## 产物与校验

| 模式 | JAR | 编译范围 | 运行依赖 |
| --- | --- | --- | --- |
| full | `dist/vangogh-0.1.0.jar` | 全部生产 Java 源码与资源 | Forge / Minecraft / immortal / immortal_dlc |
| lab | `dist/vangogh-starry-vfx-lab-0.1.0.jar` | 共享视觉、声音 Mixin 和独立 lab 入口 | Forge / Minecraft |

两包同 modid，不得同时安装。lab 不含职业注册、职业 HUD 或外部框架。`tools/native-src/` 是独立测试探针，不会进入两种发行包。

构建器检查 JDK 17、真实框架身份与 API、Java class major 61、必要 Shader / 图集 / 音效和客户端 Mixin 登记。源码在编译期间改变会导致失败。ZIP 时间固定，相同输入可复现产物。

资源打包已排除未使用的历史 `brush_atlas.png` 和 `textures/vfx/oils/` 源图。当前必需素材检查使用真实运行的油彩图集、刀痕遮罩、两张彩蛋图与画布 Shader，不要求恢复旧源图。

每次尝试写入 `out/local-builds/<时间>-<模式>/`，其中 `metadata.json` 记录输入与源文件哈希、classpath、编译结果和产物 SHA-256，另有 `build.log`、`javac.log` 与 `javac.args`。成功产物旁写 `.jar.sha256`。`--compile-only` 不覆盖发行包；失败尝试也可能留下上次成功的 `dist`，应以本次成功元数据为准。

最终已验证输入包括 JDK 17.0.1、Forge 47.4.23、核心 SHA-256 `c2358f80a4c850a7cd5b388fbcccf41e6d7f7ed0572e974f77b77692e8fc8639`、真实框架 2.7.2 SHA-256 `ce043716b6d0af86272ed89c4b191297a700ac6ccfcb80e509f2998c834a1ff6`。

`javac @argfile` 以 UTF-8 写入 ASCII 临时路径，使用 `-J-Dfile.encoding=UTF-8` 解析中文源码与依赖路径。编译通过只证明构建和封包，原生渲染、远程多人及第三方光影分别验证。

## 专项检查

针对一次成功 full 构建执行真实封包和旧通道字节对照，参数使用实际生成目录和旧包：

```powershell
python tools/starry-night/repaint/check_network.py `
  --build 'out/local-builds/<时间>-full' `
  --old-jar 'D:/path/to/previous/vangogh-0.1.0.jar'
```

概率与新封包检查源码为 `tools/starry-night/easter/EasterChecks.java`，其 classpath 取自同次 full 构建元数据。`easter/check.py` 还依赖已有导出场景与本地 OpenGL，不能把它当作刚 clone 后独立运行的一键测试。其他 GPU / 原生工具的依赖和历史边界见 [工具说明](../../tools/starry-night/README.md)。
