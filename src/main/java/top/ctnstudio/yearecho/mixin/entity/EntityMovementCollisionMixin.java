package top.ctnstudio.yearecho.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

import java.util.List;

@Mixin(Entity.class)
public abstract class EntityMovementCollisionMixin {
	@Shadow
	private static List<VoxelShape> collectColliders(Entity entity, Level level, List<VoxelShape> collisions, AABB box) {
		throw new AssertionError();
	}

	@WrapOperation(
			method = "collide",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	private List<VoxelShape> yearEcho$entityShapes(
			Level level,
			Entity mover,
			AABB box,
			Operation<List<VoxelShape>> original) {
		return EntityMovementContacts.enabled(mover)
				? EntityMovementContacts.ordinaryShapes(level, mover, box)
				: original.call(level, mover, box);
	}

	@WrapOperation(
			method = "collide",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/entity/Entity;collideBoundingBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/Level;Ljava/util/List;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 yearEcho$clipMovement(
			Entity mover,
			Vec3 motion,
			AABB box,
			Level level,
			List<VoxelShape> shapes,
			Operation<Vec3> original,
			@Share("propContacts") LocalRef<List<OrientedBox>> shared) {
		if (!EntityMovementContacts.enabled(mover)) {
			return original.call(mover, motion, box, level, shapes);
		}
		var contacts = EntityMovementContacts.find(mover, motion, box);
		if (contacts.isEmpty()) {
			return original.call(mover, motion, box, level, shapes);
		}
		shared.set(contacts);
		AABB swept = box.expandTowards(motion);
		if (mover instanceof Player && motion.y <= 0 && motion.horizontalDistanceSqr() > 0) {
			swept = swept.expandTowards(0, mover.maxUpStep(), 0);
		}
		return EntityMovementContacts.clip(mover, motion, box,
				collectColliders(mover, level, shapes, swept), contacts);
	}

	@WrapOperation(
			method = "collide",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/entity/Entity;collectCandidateStepUpHeights(Lnet/minecraft/world/phys/AABB;Ljava/util/List;FF)[F"))
	private float[] yearEcho$propStepHeights(
			AABB box,
			List<VoxelShape> shapes,
			float maxStep,
			float deltaY,
			Operation<float[]> original,
			@Share("propContacts") LocalRef<List<OrientedBox>> shared) {
		float[] heights = original.call(box, shapes, maxStep, deltaY);
		List<OrientedBox> contacts = shared.get();
		return contacts == null ? heights
				: EntityMovementContacts.stepHeights((Entity) (Object) this, box, maxStep, deltaY, heights, contacts);
	}

	@WrapOperation(
			method = "collide",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/entity/Entity;collideWithShapes(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/List;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 yearEcho$clipStep(
			Vec3 motion,
			AABB box,
			List<VoxelShape> shapes,
			Operation<Vec3> original,
			@Share("propContacts") LocalRef<List<OrientedBox>> shared) {
		Entity mover = (Entity) (Object) this;
		List<OrientedBox> contacts = shared.get();
		if (contacts == null) {
			return original.call(motion, box, shapes);
		}
		return EntityMovementContacts.clip(mover, motion, box, shapes, contacts);
	}
}
