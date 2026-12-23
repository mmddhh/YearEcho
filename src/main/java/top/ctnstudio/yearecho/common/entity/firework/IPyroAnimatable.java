package top.ctnstudio.yearecho.common.entity.firework;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

public interface IPyroAnimatable extends GeoEntity {
	RawAnimation BURN = RawAnimation.begin().thenLoop("animation.yearecho.pyro.burn");
	RawAnimation RECOIL = RawAnimation.begin().thenPlay("animation.yearecho.pyro.recoil");

	default String pyroVisualKey() {
		return BuiltInRegistries.ENTITY_TYPE.getKey(((Entity) this).getType()).getPath();
	}

	boolean isPyroActive();

	float remainingFuseTicks(float partialTick);

	float fuseRemainingRatio(float partialTick);

	default float fuseProgress(float partialTick) {
		return 1 - fuseRemainingRatio(partialTick);
	}

	default long lastShotTime() {
		return Long.MIN_VALUE;
	}

	default void registerPyroControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "burn", 0, state -> state.setAndContinue(BURN)));
		if (this instanceof FireworkCarrierEntity carrier && carrier.isSalvo()) {
			controllers.add(new AnimationController<>(this, "recoil", 0, state -> PlayState.STOP)
					.triggerableAnim("shot", RECOIL));
		}
	}
}
