# 年声送福 1.21.1 工程核对

仅适用于本仓库 NeoForge 1.21.1。版本和运行环境以 [项目技能](../../../.agents/skills/minecraft-mod-development/SKILL.md) 与构建配置为准。项目正式设计保留在原 docs，避免复制。当前工作区有其他版本的同名材料，操作和验收限定本仓。

## 源码边界

本项目 Java 根包为 top.ctnstudio.yearecho。world 放方块、物品、实体、方块实体和菜单。common 放双端共享的数据及玩法逻辑，server 放服务端调度与结算，events 接入事件并分发。客户端 HUD 独立放 client.gui.hud，注册层只绑定图层顺序和绘制入口。其余按 data、network、registry、mixin、api、util、gametest 分工，客户端事件与公共事件隔离。公共代码不直接依赖客户端类。业务资源使用 yearecho，联动和原版覆盖按既有契约核对。新增注入需核对 yearecho.mixins.json 和加载器元数据。interfaces.json 与 accesstransformer.cfg 按需使用，新增时核对构建、目标签名、实际实现、端侧和产物，禁止空占位。

## 验证

用 ai_lint.py inspect . 核对项目规则和管理员层。AI-Lint 的 mc-layout 负责路径和元数据初筛。发布前运行 `verifyReleaseDependencies` 比较 Gradle 解析出的两个 JAR 内部版本、项目属性及加载器依赖范围。更新前置时同时更新发布清单。发布要求见 [项目入口](../../../AGENTS.md)，用 ai_lint.py package . <已有发布ZIP> 对照 [发布清单](../../lint/package.json)。源码未变更时不为检查重新打包，既有包通过不代表当前未提交源码已验证。
