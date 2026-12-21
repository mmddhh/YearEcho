package top.ctnstudio.yearecho.mixin.entity;

import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.events.BasinHeadLandingEvents;

@Mixin(EntityLookup.class)
public abstract class PhysicsPropTrackingMixin {
	@Inject(method = "add", at = @At("TAIL"))
	private void yearEcho$trackProp(EntityAccess entity, CallbackInfo callback) {
		if (!(entity instanceof PhysicsPropEntity prop)) {
			return;
		}
		EntityLookup<?> lookup = (EntityLookup<?>) (Object) this;
		if (lookup.getEntity(entity.getUUID()) != entity || lookup.getEntity(entity.getId()) != entity) {
			return;
		}
		BasinHeadLandingEvents.trackProp(prop);
	}

	@Inject(method = "remove", at = @At("HEAD"))
	private void yearEcho$untrackProp(EntityAccess entity, CallbackInfo callback) {
		if (entity instanceof PhysicsPropEntity prop) {
			BasinHeadLandingEvents.untrackProp(prop);
		}
	}
}
