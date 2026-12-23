---
name: minecraft-mod-development
description: 在年声送福（YearEcho）的 Minecraft Java 1.21.1 NeoForge 分支开发、维护或排查模组与资源。
---

# Minecraft 1.21.1 · NeoForge

- 基线为 Minecraft `1.21.1`、NeoForge `21.1.268`、JDK `21`、ModDevGradle `2.0.149` 和 Gradle Wrapper `9.2.1`。开工时核对 `gradle.properties`、`build.gradle` 和 wrapper 配置。[NeoForge 官方 MDK 固定 ZIP](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle/archive/82b1a8d55938b8209e09848c626e5b8d0f9caaf9.zip)
- 优先使用 `minecraft-modding`、`mc-mod-operations` 和 `minecraft-modder-neoforge` 技能。按 1.21.1 的注册、事件和资源格式实现，核对 `src/main/templates/META-INF/neoforge.mods.toml` 以及同版本实际依赖的签名。注册优先复用延迟注册，客户端类限定在客户端入口。
- 玩法状态由服务端负责。普通结构化资源与数据使用 DataGen。模型、动画、着色器、特效、贴图、音频及加载器与 Mixin 元数据可保留为手写资产。Java 类型通过 `import` 引入。
- 以本分支配置和同版本官方资料为准，保留无关改动。安装、联网下载、构建、DataGen、IDE 同步、运行游戏和发布按任务授权执行，分别记录静态检查、编译、数据和实机验证。

包结构、访问机制和已有发布包核验见[工程核对](../../../.ai-workflow/docs/standards/package.md)。

## 开发短路径

- 先确认本次目标端，跨 Java 版本先做 1.21.1，再移植。简单改动不全跑、不启动客户端。已有结果仍适用就复用，不为凑齐步骤重复执行。明确的测试要求与禁令优先。
- 在本仓根目录运行 `python -BX utf8 .agents/skills/minecraft-mod-development/scripts/yearecho.py` 查看三版工作树摘要。按需选 `advancement`（静态核对）、`compile`（并行增量编译）、`data`（生成和转换）、`test`（隔离 GameTest）或 `check`（更广验证）。不是顺序清单。只改文字就看差异；普通成就、标签或配方先核对目标数据和必要编译，不附带物理、模型和全客户端回归。
- 使用[跨版本工作流](workflow.md)查询版本、参数和边界。同步同构 Java 片段前先对指定文件 `capture`，变更后只审差异；生成资源按路径、翻译按键同步。遇到映射歧义停在该文件，禁止全目录覆盖。玩法先同步腾讯文档，已有行按表批量更新与回读。

## 跨版本同步手写模型

在 1.21.1 工程根目录运行 [Sync-Models.ps1](scripts/Sync-Models.ps1)，从当前工作树同步到同级的 Forge 1.20.1 和 NeoForge 26.1.2 工程。

```powershell
$sync = '.\.agents\skills\minecraft-mod-development\scripts\Sync-Models.ps1'
& $sync -Model firecracker_normal, iron_basin, firecracker_two_stage
& $sync -Model block/firework_rack, festival/gui/firework/sparkler
& $sync -All -WhatIf
```

- GeckoLib 实体模型可用短名，也可用 `geo/entity/名称`。脚本一并同步同名贴图和动画，鞭炮模型也会带上擦炮贴图。26.1.2 的模型和动画分别写入 `geckolib/models/` 和 `geckolib/animations/`，文件后缀为 `.json`。带定位点的顶层骨骼会包一层无位移的空根，保留原名和动画引用，避免 GeckoLib 5.5.3 重复注册定位点。
- 普通模型用相对于 `models/` 的路径。脚本同时同步它引用的本模组贴图及手写父模型。贴图存在 `.png.mcmeta` 时会一并同步。
- 渲染代码使用不同名的贴图或动画时，通过 `-Texture geo/entity/贴图名` 或 `-Animation entity/动画名` 指定，路径省略扩展名。
- `-All` 选择全部手写模型，`-WhatIf` 预览写入，去掉它即可执行。脚本只写内容有变化的资源。生成模型沿用 `preparePortResources`，自定义加载器按目标版本的格式处理。
- 模型主体尺寸、朝向或挂点发生变化时，按需同步对应的碰撞、渲染和粒子代码。

### 烟花模型与定位器

- 注册名按品种使用 `firecracker_*`、`firework_tube_*`、`firework_*`。模型和纹理分别放在 `firecracker/`、`firework/tube/`、`firework/`。鞭炮与擦炮共享 `firecracker/normal`，大鞭炮手持模型与实体共用贴图。
- 所有模型使用 `root` 根骨骼。点燃火光使用唯一的 `spark`。礼花发射口从 `launch_01` 连续编号。挂鞭自下而上按 `layer_01` 分层，每个 `cracker_01` 对应同号 `burst_01`。保留模型局部坐标、父级和旋转，编号按燃放次序排列。
- 修改任一定位器后运行 `Sync-Models.ps1` 对应品种。脚本通过 `firework_locators.py` 提取父级变换，更新三版 `firework_locators.json`。网易使用 `tools/import_assets.py` 导入相同数据和模型。增加炮节时需同时更新预期数量的验证用例。

## 包、注册与资源标识

- 自动订阅按功能域放在 `events`，客户端入口放在 `events.client` 并限定 `Dist.CLIENT`。FML 4.0.45 按事件是否实现 `IModBusEvent` 选择总线，省略 `bus` 参数。同一物理端、总线与事件类型使用唯一入口，业务由入口委托。

- 按类型和运行边界组织包，再在类型包下按内容族分组，如 `world.block.firecracker` 和 `common.gameplay.firecracker.fuse`。按实际类创建包，遵循[源码边界](../../../.ai-workflow/docs/standards/package.md#源码边界)。公共类不得依赖客户端专用类型。
- `registry` 按注册类型集中声明 holder 和标签键，调用方直接引用相应注册项。每个独立注册项在自身声明处确定名称，避免通用 `NAME`、跨注册类型复用名称常量或重复别名。同一项的名称需要多处使用时，以注册回调提供的 ID 或 holder 的 ID 为准。块物品从块 holder 的 `getId()` 派生注册名，在注册 supplier 内延迟调用块 holder 的 `get()`。
- `YearEcho.MOD_ID` 是 Java 入口中唯一的模组命名空间常量。公共资源 ID 在 `common.resource` 按资源类型定义，由运行时消费者与 DataGen 共享。网络协议 ID 在对应载荷声明处独立定义，即使路径同名也遵循各自的兼容性约定。
- `data.ModDataGenerators` 集中注册生成器，按 `includeClient()` 和 `includeServer()` 保留两类开关。模型、语言和粒子资源生成器放 `data.client`，配方、战利品和标签生成器放 `data.server`。生成文件进入 `src/generated/resources`，生成缓存排除在资源集外。

## 编码与实现细节

- 优先使用普通 `final class` 替代 `record`（尤其是状态数据与网络载荷），保留字段与行为的后续扩展性。
- 需要网络同步的 `DataComponentType` 必须显式配置 `.networkSynchronized(...)` `StreamCodec`。
- 统一使用 `org.jetbrains.annotations.Nullable`，不与 `javax.annotation.Nullable` 混用。
- 方块与物品交互按实际是否产生状态变化返回结果，避免已处于目标状态时继续空摆手；带构造参数的方块需配套完整 `MapCodec`。
- DataGen 方块模型的 `element()` 须显式配置面映射（如 `.allFaces(...)` 或 `.face(...)`），避免生成缺少 `faces` 的不可见元素。
