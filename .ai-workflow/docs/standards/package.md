# 年声送福 1.21.1 工程核对

仅适用于本仓库 NeoForge 1.21.1。版本和运行环境以 [项目技能](../../../.agents/skills/minecraft-mod-development/SKILL.md) 与构建配置为准。项目正式设计保留在原 docs，避免复制。当前工作区有其他版本的同名材料，操作和验收限定本仓。

## 源码边界

本项目 Java 根包为 top.ctnstudio.yearecho。沿用 common、client、server、events、data、network、registry、mixin、api、util、gametest 的现有职责，客户端事件与公共事件隔离。公共代码不直接依赖客户端类。业务资源使用 yearecho，联动和原版覆盖按既有契约核对。新增注入需核对 yearecho.mixins.json 和加载器元数据。interfaces.json 与 accesstransformer.cfg 按需使用，新增时核对构建、目标签名、实际实现、端侧和产物，禁止空占位。

## 验证

用 ai_lint.py inspect . 核对项目规则和管理员层。AI-Lint 的 mc-layout 负责路径和元数据初筛。发布要求见 [项目入口](../../../AGENTS.md)，用 ai_lint.py package . <已有发布ZIP> 对照 [发布清单](../../lint/package.json)。源码未变更时不为检查重新打包，既有包通过不代表当前未提交源码已验证。
