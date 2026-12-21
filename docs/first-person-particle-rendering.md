# 1.21.1 NeoForge 第一人称粒子渲染补记

本记录接续[跨版本渲染约定](../../docs/first-person-particle-rendering.md)，仅适用于 `neo/1.21.1_dev`。

## 2026-12-22 二轮调整

香与仙女棒以第三人称现有效果为基准。第一人称通过 `SparklerHand` 取得当前手的模型挂点，经 `HeldEffects.viewPoint` 转到视图空间。`ItemInHandRendererMixin` 在手部缓冲提交后调用 `FirstPersonParticleManager.renderHandParticles`，沿用手部投影和深度测试。主副手分别按游戏刻去重，切换视角、退出或重载时清理手部队列。

| 物品 | 第一人称 | 第三人称和世界路径 |
| --- | --- | --- |
| 长筒礼花 | 整体后收 0.20，手臂绘制后沿筒身局部负 Y 再移 0.14。左右手镜像，后坐力和 `launch_01` 炮口位置沿用同一变换。 | 原有世界发射路径不变。 |
| 打火机 | 保留 0.78 模型和 0.24 火焰缩放。 | 手臂俯仰改为 −0.95 弧度，模型缩放 0.48。`LighterModel` 的 `grip` 和 `flame` 控制左右手握点及火焰，`tool/lighter_flame` 局部缩放 0.15。换手中物品、切回第一人称或超过两刻未更新时移除发射器。 |
| 仙女棒 | 每两刻在棒尖发射一次 `firework/hand_ignition_spark`，局部缩放 0.64，`variable.yearecho_size_reduction` 为 0.5。复用 `common/ignition_spark` 的纹理和公式，启用局部位置与旋转，去掉世界碰撞，避免视图坐标误撞世界原点。 | 手持沿用 `IgnitionSparks.emitSparkler`。掉落仙女棒也走同一入口，其他掉落物保持普通火星。 |
| 香 | 调用原版 `ParticleEngine.makeParticle` 创建独立实例。每刻生成 0.75 倍火苗，每四刻生成 0.5 倍烟雾，烟雾初始竖直速度为 0.01。保留原版纹理动画、寿命和运动，关闭方块碰撞。光照以眼睛附近为基准，绘制时抵消坐标偏移。 | 保留 `HeldEffects.emit` 中原版 `FLAME` 和 `SMOKE` 的节奏与缩放。 |

`HeldEffects.matchesView` 排除本地第一人称的世界发射。手部香火只进独立队列，手部仙女棒只进手部管理器。`FirecrackerEffects.tickSparks` 的玩家分支仅维持音效。旧星芒和柔光香火资源不再用于手持渲染。

## 验证和上游衔接

- ParticleStorm 1.7.2 的 `_addParticle`、`_getParticlesForEmitter`、`tick` 和 `removeAll` 签名已核对。保留 `MolangParticleEngineMixin`，待 [ParticleStorm PR #35](https://github.com/westernat/ParticleStorm/pull/35) 合并并发布后再迁移到管理器注册接口。
- 手部和世界火星定义已逐项对比。除标识符、局部空间和碰撞配置外，渲染参数与组件一致。
- `runData --offline`、`compileJava compileVerificationJava`、`check --offline`（含 `verifySimulation`）和 `git diff --check` 通过。
- 未运行游戏或 GameTest。双手构图、火焰朝向、手部遮挡与实际像素表现尚未实机验收。
