# 素材来源

生产素材位于 `src/main/resources/assets/vangogh/`，构建直接使用已保存文件，无需调用生图服务。

| 素材 | 来源 / 用途 |
| --- | --- |
| 既有职业、天赋与物品图标 | 上游使用大都会博物馆 Met Open Access 的梵高原作裁切，保留原生成工具 |
| `textures/vfx/knife_mask.png` | 油彩刀痕 / 材质遮罩，生成过程保留在历史工具中 |
| `textures/vfx/oil_atlas.png` 及其 `.mcmeta` | 当前实际使用的油画笔触、星月、柏树 / 村落图集；打包工具在 `repaint/`、`material/` 中 |
| `textures/vfx/easter/naiwa_night.png` | 按用户提供的站姿参考进行油画转换，实际输出 1024×1024 |
| `textures/vfx/easter/naiwa_day.png` | 按用户提供的大笑参考进行油画转换，实际输出 1254×1254 |
| `sounds/starry/*.ogg` | 八段原创合成音效，生成器 `tools/starry-night/generate_audio.py`，48 kHz 立体声 |

新增油画素材使用用户配置的 Images API / `gpt-image-2.6` 实际生成。两张彩蛋图分别调用一次 `/images/edits`，自动重试 0 次；圆形裁切、渐显和边缘融合由生产 Shader 完成。原始参考图片不随仓库发布。

素材引用复核后，四张旧 `textures/vfx/oils/*.png` 和未使用的 `brush_atlas.png` 已从当前仓库及发行包移除，共 7,299,719 字节。它们属于历史源图 / 旧图集，只在制作者本地留存；运行直接使用已打包的 `oil_atlas.png`。忽略规则与构建过滤阻止这些历史素材再次进入提交或 JAR。

剩余新增纹理均有生产 Java 引用，八段 Ogg 均由声音事件及时间线使用。Shader 包含当前油彩 / 画布路径和仍会在资源注册阶段加载的后处理依赖，因此保留。文件与引用的逐项清单见 [资源审计](resource-audit-20261207.json)。

提示词与历史提交逻辑保留在生图脚本中，凭据由本机配置读取；仓库不包含 API 密钥。生成脚本默认本机路径仅记录制作环境，使用者需准备自己的配置和参考素材。本次 GitHub 整理没有新增生图请求。

仓库许可证见 [LICENSE](../../LICENSE)；第三方原作、参考角色及外部依赖的权利按各自来源，不因源码许可证发生变更。
