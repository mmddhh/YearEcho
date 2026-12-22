package top.ctnstudio.yearecho.mixin.client;

import org.mesdag.particlestorm.particle.EmitterPreset;
import org.spongepowered.asm.mixin.Mixin;
import top.ctnstudio.yearecho.client.decoration.FirstPersonParticleEmitter;

@Mixin(value = EmitterPreset.class, remap = false)
abstract class EmitterPresetMixin implements FirstPersonParticleEmitter.CopyablePreset {
	@Override
	public EmitterPreset yearecho$copy() {
		// 共享已编译的组件，避免重新构造预设时再次编译表达式、触发加载事件。
		try {
			return (EmitterPreset) super.clone();
		} catch (CloneNotSupportedException impossible) {
			throw new AssertionError(impossible);
		}
	}
}
