package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.mesdag.particlestorm.api.IMolangParticleInstance;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.ctnstudio.yearecho.client.decoration.FirstPersonParticleEmitter;
import top.ctnstudio.yearecho.client.decoration.FirstPersonParticleManager;

import java.util.Queue;

@Mixin(value = MolangParticleEngine.class, remap = false)
public abstract class MolangParticleEngineMixin {
	@Inject(method = "_addParticle", at = @At("HEAD"), cancellable = true)
	private static void yearEcho$add(IMolangParticleInstance particle, CallbackInfo callback) {
		if (particle.getEmitter() instanceof FirstPersonParticleEmitter) {
			FirstPersonParticleManager.addParticle(particle);
			callback.cancel();
		}
	}

	// ParticleStorm 在生成每个粒子前检查发射器上限。发射器 ID 只在所属管理器内唯一。
	@Inject(method = "_getParticlesForEmitter", at = @At("HEAD"), cancellable = true)
	private static void yearEcho$particles(ParticleEmitter emitter, CallbackInfoReturnable<Queue<IMolangParticleInstance>> callback) {
		if (emitter instanceof FirstPersonParticleEmitter hand) {
			callback.setReturnValue(FirstPersonParticleManager.particles(hand));
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void yearEcho$tick(Minecraft minecraft, LocalPlayer player, CallbackInfo callback) {
		FirstPersonParticleManager.tick(minecraft, player);
	}

	@Inject(method = "removeAll", at = @At("TAIL"))
	private void yearEcho$clear(CallbackInfo callback) {
		FirstPersonParticleManager.clear();
	}
}
