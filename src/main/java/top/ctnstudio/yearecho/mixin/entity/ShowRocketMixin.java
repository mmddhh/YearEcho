package top.ctnstudio.yearecho.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;

@Mixin(FireworkRocketEntity.class)
public abstract class ShowRocketMixin {
	@Shadow
	private int life;
	@Shadow
	private int lifetime;
	@Unique
	private FireworkProgram yearEcho$program;
	@Unique
	private boolean yearEcho$checked;

	@Shadow
	private boolean isAttachedToEntity() {
		throw new AssertionError();
	}

	@Inject(method = "explode", at = @At("TAIL"))
	private void yearEcho$recordBloom(CallbackInfo callback) {
		FireworkRocketEntity rocket = (FireworkRocketEntity) (Object) this;
		if (rocket.level() instanceof ServerLevel level) {
			var owner = rocket.getOwner();
			PyroProgress.bloom(level, rocket, owner == null ? null : owner.getUUID());
		}
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void yearEcho$flight(CallbackInfo callback) {
		FireworkRocketEntity rocket = (FireworkRocketEntity) (Object) this;
		if (!yearEcho$checked) {
			yearEcho$program = FireworkProgram.decode(ShowItems.data(rocket.getItem()));
			yearEcho$checked = true;
		}
		if (yearEcho$program == null || isAttachedToEntity()) {
			return;
		}
		var shot = yearEcho$program.shot(0);
		if (life == 0) {
			lifetime = 10 * (shot.flight() + 1) + yearEcho$program.fuse() - 1;
			Vec3 initial = rocket.getDeltaMovement();
			if (!rocket.isShotAtAngle()) {
				initial = new Vec3(0.0, 1.0, 0.0);
			}
			rocket.setDeltaMovement(initial.normalize().scale(shot.speed() / 10.0));
		}
		if (shot.trigger() == FireworkProgram.Trigger.APEX) {
			Vec3 movement = rocket.getDeltaMovement();
			if (life > 0 && movement.y <= 0.0) {
				lifetime = life;
			} else {
				lifetime = 120;
				rocket.setDeltaMovement(movement.add(0.0, -0.05, 0.0));
			}
		} else {
			if (shot.trigger() == FireworkProgram.Trigger.IMPACT) {
				lifetime = 120;
				if (life > 0) {
					rocket.setDeltaMovement(rocket.getDeltaMovement().add(0.0, -0.04, 0.0));
				}
			}
		}
		if (!rocket.isShotAtAngle()) {
			Vec3 movement = rocket.getDeltaMovement();
			rocket.setDeltaMovement(movement.x / 1.15, movement.y - 0.04, movement.z / 1.15);
		}
	}

	@Inject(method = {"onHitBlock", "onHitEntity"}, at = @At("HEAD"), cancellable = true)
	private void yearEcho$trigger(CallbackInfo callback) {
		if (yearEcho$program != null && !isAttachedToEntity()
				&& yearEcho$program.shot(0).trigger() != FireworkProgram.Trigger.IMPACT) {
			callback.cancel();
		}
	}

	@ModifyExpressionValue(method = "tick", at = @At(value = "FIELD",
			target = "Lnet/minecraft/sounds/SoundEvents;FIREWORK_ROCKET_LAUNCH:Lnet/minecraft/sounds/SoundEvent;"))
	private SoundEvent yearEcho$launchSound(SoundEvent original) {
		var rocket = (FireworkRocketEntity) (Object) this;
		return yearEcho$program != null || rocket.getItem().has(YearEchoDataComponents.FIREWORK_TUBE_LAUNCH.get())
				? YearEchoSounds.FIREWORK_LAUNCH.get() : original;
	}
}
