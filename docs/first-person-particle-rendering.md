# 1.21.1 NeoForge 第一人称粒子渲染补记

本记录接续[跨版本渲染约定](../../docs/first-person-particle-rendering.md)，仅适用于 `neo/1.21.1_dev`。

## 2026-12-22 第四轮调整

第一人称通过 `SparklerHand` 取得当前手的模型挂点，经 `HeldEffects.worldPoint` 转到世界空间。`ItemInHandRendererMixin` 在手部缓冲提交后调用 `FirstPersonParticleManager.renderHandParticles`，沿用手部投影和深度测试。主副手分别按游戏刻去重，切换视角、退出或重载时清理手部队列。

| 物品 | 第一人称 | 第三人称和世界路径 |
| --- | --- | --- |
| 长筒礼花 | 整体后收 0.20，手臂绘制后沿筒身局部负 Y 再移 0.14。左右手镜像，后坐力和 `launch_01` 炮口位置沿用同一变换。 | 原有世界发射路径不变。 |
| 打火机 | 保留 0.78 倍 3D 模型、手臂甩盖点火和 0.24 倍火焰。`LighterModel` 直接变换 `body.flame`，挂点位于防风罩顶面中心 `[0.45, 5.01, 0]`。 | 原版手持渲染 2D 平面物品，沿用原版手臂姿势，无第三人称 3D 火焰发射器。 |
| 仙女棒 | 每两刻在棒尖发射一次 `firework/hand_ignition_spark`，局部缩放 0.64，`variable.yearecho_size_reduction` 为 0.5。复用 `common/ignition_spark` 的纹理和公式，启用局部位置与旋转，去掉世界碰撞，避免视图坐标误撞世界原点。 | 手持沿用 `IgnitionSparks.emitSparkler`。掉落仙女棒也走同一入口，其他掉落物保持普通火星。 |
| 香 | 调用原版 `ParticleEngine.makeParticle` 创建独立实例。每 6 tick 尝试生成 0.55 倍火苗，每只手最多 2 颗，逐帧跟随香头。每 10 tick 生成 0.42 倍烟雾，初始竖直速度为 0.012，随后自由上升。保留原版纹理动画和寿命，关闭方块碰撞。 | 保留 `HeldEffects.emit` 中原版 `FLAME` 和 `SMOKE` 的节奏与缩放。 |

`HeldEffects.matchesView` 排除本地第一人称的世界发射。手部香火只进独立队列，手部仙女棒只进手部管理器。`FirecrackerEffects.tickSparks` 的玩家分支仅维持音效。旧星芒和柔光香火资源不再用于手持渲染。

## 验证和上游衔接

- ParticleStorm 1.7.2 的 `_addParticle`、`_getParticlesForEmitter`、`tick` 和 `removeAll` 签名已核对。保留 `MolangParticleEngineMixin`，待 [ParticleStorm PR #35](https://github.com/westernat/ParticleStorm/pull/35) 合并并发布后再迁移到管理器注册接口。
- 手部和世界火星定义已逐项对比。除标识符、局部空间和碰撞配置外，渲染参数与组件一致。
- 第四轮通过 `compileJava compileVerificationJava`、`check --offline`（含 `verifySimulation`）与 `git diff --check`。1.21.1 隔离服务端的 19 项必测 GameTest 均通过。
- 未启动游戏客户端。双手构图、火焰朝向、手部遮挡与实际像素表现尚未实机验收。
