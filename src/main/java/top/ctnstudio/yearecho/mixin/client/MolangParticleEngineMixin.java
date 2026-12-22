package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.decoration.FirstPersonParticleManager;

@Mixin(value = MolangParticleEngine.class, remap = false)
public abstract class MolangParticleEngineMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void yearEcho$tick(Minecraft minecraft, LocalPlayer player, CallbackInfo callback) {
		FirstPersonParticleManager.tick(minecraft, player);
	}

	@Inject(method = "removeAll", at = @At("TAIL"))
	private void yearEcho$clear(CallbackInfo callback) {
		FirstPersonParticleManager.clear();
	}
}
