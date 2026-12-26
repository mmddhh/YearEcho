package top.ctnstudio.yearecho.mixin.entity;

import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(FireworkRocketEntity.class)
public interface FireworkRocketAccessor {
	@Invoker("explode")
	void yearEcho$explode();

	@Invoker("dealExplosionDamage")
	void yearEcho$damage();
}
