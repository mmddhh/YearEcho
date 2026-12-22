package top.ctnstudio.yearecho.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FireworkParticles;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;

@Mixin(FireworkParticles.Starter.class)
public abstract class FireworkStarterMixin {
	// The first call plays the blast. The second plays the optional twinkle.
	@WrapWithCondition(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
	private boolean yearEcho$playBlast(ClientLevel level, double x, double y, double z, SoundEvent sound,
	                                  SoundSource source, float volume, float pitch, boolean delay) {
		return !((Object) this instanceof FireworkEffects.VisualStarter);
	}
}
