package top.ctnstudio.yearecho.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FireworkParticles;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;

@Mixin(FireworkParticles.Starter.class)
public abstract class FireworkStarterMixin {
	// The first call plays the blast. The second plays the optional twinkle.
	@WrapOperation(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
	private void yearEcho$playSound(ClientLevel level, double x, double y, double z, SoundEvent sound,
	                               SoundSource source, float volume, float pitch, boolean delay, Operation<Void> original) {
		boolean twinkle = sound == SoundEvents.FIREWORK_ROCKET_TWINKLE || sound == SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR;
		if (!twinkle && (Object) this instanceof FireworkEffects.VisualStarter) { return; }
		// Vanilla samples use 16 blocks per unit of volume for both calls.
		original.call(level, x, y, z, sound, source, 1.875F, pitch, delay);
	}
}
