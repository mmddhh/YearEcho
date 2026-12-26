package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ParticleEngine.class)
public interface ParticleEngineAccessor {
	@Invoker("makeParticle")
	@Nullable Particle yearecho$makeParticle(ParticleOptions type, double x, double y, double z, double vx, double vy, double vz);
}
