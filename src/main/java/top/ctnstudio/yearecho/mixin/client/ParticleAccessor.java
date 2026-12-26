package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticleAccessor {
	@Accessor("hasPhysics")
	void yearecho$setPhysics(boolean enabled);

	@Accessor("xo")
	double yearecho$previousX();

	@Accessor("yo")
	double yearecho$previousY();

	@Accessor("zo")
	double yearecho$previousZ();

	@Accessor("xo")
	void yearecho$setPreviousX(double x);

	@Accessor("yo")
	void yearecho$setPreviousY(double y);

	@Accessor("zo")
	void yearecho$setPreviousZ(double z);
}
