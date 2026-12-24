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

遇到相同异常时，先在同一工作树用 Gradle 的 `runData` 对照。此次执行 `.\gradlew.bat runData --offline` 成功，日志出现 `All providers took` 和 `BUILD SUCCESSFUL`。离线模式仅记录当时的验证条件。重复模块的具体来源尚未确认。

- 若只有 Application 启动失败，继续用 Gradle 生成数据。排查时对比两个入口实际使用的 JDK、模块路径和类路径，确认加载器来自哪些位置。
- 若两个入口均报相同异常，检查运行时依赖及模块路径中加载器的来源和版本。仅凭模块重名无法断定存在两份物理 JAR。
- 若日志已进入 `Starting provider` 后才报模型或贴图缺失，按资源引用排查。先确认资源是否已迁移或有意删除，再修正生成器引用。
