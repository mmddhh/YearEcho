# 三版 Java 开发短路径

在 1.21.1 仓库根执行，使用 Python 3.10+ 标准库。每次选一个合适入口，不把下列示例串成固定流水线。三个工程为同级独立仓库，不含基岩版。脚本不提交、推送、安装、启动客户端或生成交付包。

| 版本 | Gradle 启动 / Java 编译 | 数据与 API 差异 |
|---|---|---|
| 1.21.1 NeoForge | 21 / 21 | 主实现，YearEcho 注册类，ResourceLocation，数据组件，单数数据目录 |
| 1.20.1 Forge | 21 / 17 | Mod 注册类，Forge 事件和 NBT，复数数据目录，由主版转换后选择性同步 |
| 26.1.2 NeoForge | 25 / 25 | Mod 注册类，Identifier，ValueInput/Output，渲染状态提取，独立 generateData |

## 选最小证据

```powershell
$tools = '.agents/skills/minecraft-mod-development/scripts'
python -BX utf8 "$tools/yearecho.py" status
python -BX utf8 "$tools/yearecho.py" advancement --id mischief --any-of shatter_fragile chest_prank
python -BX utf8 "$tools/yearecho.py" compile
python -BX utf8 "$tools/yearecho.py" compile --versions 1.20.1
python -BX utf8 "$tools/yearecho.py" data --dry-run
python -BX utf8 "$tools/yearecho.py" test --case new_physical_forms
python -BX utf8 "$tools/yearecho.py" test --versions 1.21.1
python -BX utf8 "$tools/yearecho.py" check --versions 1.21.1
```

- 默认只看工作树摘要和相对 HEAD 的空白检查，最多展示每版前 10 个变更。选定范围时可直接用 Git 查看具体路径。进度静态检查只针对有中英文翻译的模组进度，核对条件组、触发器注册名、图标字段与翻译键；不证明游戏内解锁。
- 构建模式支持 --dry-run 预览命令，默认 Gradle 离线、并行不同工程；可用 YEARECHO_JAVA_21、YEARECHO_JAVA_25 指定本机 JDK 根目录。缓存或工具链缺失先报告，不自动安装或切换联网；--online 仅用于已获授权的依赖解析。首次运行 Gradle Wrapper 前确认已有对应缓存。每版日志在各自 build/yearecho-flow 下。摘要显示单版耗时和总墙钟时间。重连先查对应日志和进程，不能仅凭日志文件存在判定成功。失败只重跑受影响版本。
- test 仅单独运行隔离的 runGameTestServer，不隐含 check。26.1.2 支持单个注册 ID（不带命名空间），必须匹配且只通过一项。旧版使用 --versions 显式选择该版注册的整套测试，不支持 --case，不自动扩大范围。check 按项目已有依赖执行，可能涉及模型或构建产物；不等于 GameTest。禁止测试时两者均不调用。
- data 实际执行时会写各自主工程生成目录。先确认无并行生成和待保留的手改。1.21.1 在同一次 Gradle 调用中依次 runData、preparePortResources，26.1.2 并行 generateData；不向 Forge 源目录自动复制。无需新数据时跳过。

## 源码与资源移植

```powershell
python -BX utf8 "$tools/ports.py" capture registry/YearEchoCriteriaTriggers.java
python -BX utf8 "$tools/ports.py" source registry/YearEchoCriteriaTriggers.java --versions 26.1.2
python -BX utf8 "$tools/ports.py" resource data/yearecho/advancements/mischief.json
python -BX utf8 "$tools/ports.py" resource assets/yearecho/lang/zh_cn.json --keys advancements.yearecho.mischief.title advancements.yearecho.mischief.description
```

- capture 在修改主版**之前**记录此文件三版当前内容，保留已有未提交差异。快照仅存于主版 build/yearecho-flow，同一路径再次 capture 会更新基线。先前没有快照就手工移植，不以 HEAD 冒充本次基线。source 在修改**之后**比较增量，按公共包下相对路径及少量已知命名差异生成补丁。仅做文本映射，不能自动处理加载器、组件、事件签名或复杂移植。目标已变化、上下文冲突、删除源文件时停止，按版本人工处理。
- resource 仅接收单个已转换的 Forge 相对路径，须有主版对应输入，语言文件必须传精确键。仅用本次成功生成或已确认仍有效的转换结果，旧目录不整包覆盖。模型沿用 [Sync-Models.ps1](scripts/Sync-Models.ps1) 的 -WhatIf。
- source 和 resource 不写源码。先审核输出的完整补丁和目标工作树，在三仓公共父目录交正式 apply_patch 应用。不要把未经审查的输出交给命令解释器。补丁过大时分开修改，确认无无关格式变化。

## 腾讯文档：同表批处理

先按[项目协作约定](../../../AGENTS.md)核对项目和授权，优先使用会话已有腾讯文档 MCP。需要批量调整已存在的记录时，[sheet_batch.py](scripts/sheet_batch.py) 可接收同一会话已验证的同步调用函数 call（接收 smartsheet.list_records 等方法名和关键字参数，返回结构化字典）。工具本身不连接账号、读取凭据或启用服务。没有适配器就直接使用原生 MCP，不另建连接器。

```python
from sheet_batch import SheetBatch
batch = SheetBatch(call)
changes = {record_id: (expected_identity, {'1.21.1': (old_text, new_text)})}
preview = batch.update('bSDLMk', changes)
```

仅在授权且预览符合范围时用同一实例传 apply=True。只允许现有行的 Java 平台和指定规则文本；核对记录 ID、名称或注册 ID、当前原文和字段类型。受保护列只读。按表一次提交变化，分页回读并核对负责人、勾选及目标值。相同请求无写入；冲突或写后异常先核对现状，不自动覆盖、重试或回滚。新增记录、富文本和其他字段按团队流程单独处理。
