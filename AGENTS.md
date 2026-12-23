# 年声送福（YearEcho）模组开发规范

## 跨版本第一人称粒子规则

请先阅读仓库级的[第一人称粒子渲染记录](../docs/first-person-particle-rendering.md)。本分支的第一人称粒子必须在手部渲染阶段提交，第一人称路径不得重复调用世界粒子发射。新增带第一人称粒子的物品时，按该记录同步处理 1.20.1、1.21.1、26.1.2 和网易基岩版。

## 强制协作约定

- **腾讯文档必须优先更新**：新增或调整玩法机制、物品、方块、实体、配方或进度成就时，须优先同步更新腾讯文档项目策划表及对应副表，确保策划与开发状态保持一致。

## 按需阅读

- 仅处理本仓库 1.21.1 时，从[工作流索引](.ai-workflow/docs/README.md)查询工程和包体检查。过程材料统一按日期分类，历史交接不继承授权。

- 开发、维护或排查本分支模组与资源时，读取[本分支 Minecraft 开发技能](.agents/skills/minecraft-mod-development/SKILL.md)。
- 准备团队工具、接入腾讯文档、更新策划表或核对团队验收流程时，读取[团队工具与协作速查](docs/team-tools.md)。

## Java 1.21.1 发布打包约定

- Minecraft Java 1.21.1 的 NeoForge 发布包先运行 `.\gradlew.bat build releaseMod --no-daemon`，同一任务输出同名 JAR 和 ZIP 到 `build/release`。发布前可单独跑 `verifyReleaseDependencies` 核对运行依赖，不生成发布包。
- 发布 ZIP 采用前置 JAR 加主模组 JAR 的格式。ZIP 根目录只放 `mods/` 目录，不加入 README、许可证、源码、构建缓存或其他说明文件。
- `mods/` 内固定包含主模组 JAR、`ParticleStorm-neoforge-1.21.1-版本.jar` 和 `geckolib-neoforge-1.21.1-4.9.6.jar`，共 3 个 JAR。
- ZIP 使用 `1.21.1-NeoForge-<mod_version>-<yyyyMMdd-HHmmss>.zip` 命名，主模组 JAR 使用同一时间戳。Minecraft 本体和 NeoForge 加载器不放入 ZIP。
- Curios、JEI、Jade、森罗物语、Sodium、Iris 作为开发或可选运行依赖处理，不纳入这个发布 ZIP，除非用户另行指定。
