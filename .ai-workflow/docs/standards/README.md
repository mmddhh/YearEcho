# 工程规范

- [发布打包约定](../../../AGENTS.md#java-1211-发布打包约定)
- [项目技能](../../../.agents/skills/minecraft-mod-development/SKILL.md)
- [数据生成与 FML 模块冲突](#数据生成与-fml-模块冲突)

## 数据生成与 FML 模块冲突

在 IDEA 中生成数据时，优先从 Gradle 工具窗口运行 `runData`，或在仓库根目录执行 `.\gradlew.bat runData`（macOS / Linux 使用 `./gradlew runData`）。新建或重新导入运行配置后，检查控制台任务名是否为 `:runData`。

2026-12-24，Minecraft 1.21.1、NeoForge 21.1.268、FML 4.0.45 环境下，IDEA 的 Application 配置 `Data` 启动了 `:net.neoforged.devlaunch.Main.main()`。Java 在解析模块时发现 `neoforge.coremods` 可读取多个同名的 `fml_loader` 模块，启动中断，数据生成器尚未执行。

```text
java.lang.module.ResolutionException: Module neoforge.coremods reads more than one module named fml_loader
```

本次失败日志同时出现两个 Gradle 缓存根目录。命令行运行 `runData` 成功，使用 IDEA 的 Gradle 用户目录运行 `prepareDataRun` 也成功，尚未复验 IDEA Data。两种入口共用 `build/moddev`，运行前应统一 Gradle 用户目录。通用排查步骤见全局技能 `mc-mod-operations` 的「NeoForge 数据生成与 IDEA 共用工作树」。
