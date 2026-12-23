package top.ctnstudio.yearecho.mixin.entity;

import com.google.common.collect.Iterables;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.ctnstudio.yearecho.events.BasinHeadLandingEvents;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerPlayerCollisionValidationMixin {
	@Shadow
	public ServerPlayer player;

	@WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"))
	private boolean yearEcho$validateOldPlayerBox(
			ServerLevel level,
			Entity mover,
			AABB box,
			Operation<Boolean> original) {
		if (!BasinHeadLandingEvents.hasProps(level)) {
			return original.call(level, mover, box);
		}
		if (!level.noBlockCollision(mover, box)
				|| !EntityMovementContacts.ordinaryShapes(level, mover, box).isEmpty()) {
			return false;
		}
		OrientedBox playerBox = OrientedBox.fromAabb(box);
		for (var target : BasinHeadLandingEvents.nearby(level, box)) {
			if (EntityMovementContacts.canCollide(mover, target)
					&& playerBox.intersects(EntityContactBoxes.at(target))) {
				return false;
			}
		}
		WorldBorder border = level.getWorldBorder();
		return !border.isInsideCloseToBorder(mover, box)
				|| !Shapes.joinIsNotEmpty(border.getCollisionShape(), Shapes.create(box), BooleanOp.AND);
	}

	@WrapOperation(method = "isPlayerCollidingWithAnythingNew", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/LevelReader;getCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/lang/Iterable;"))
	private Iterable<VoxelShape> yearEcho$ordinaryCollisions(
			LevelReader level,
			Entity mover,
			AABB box,
			Operation<Iterable<VoxelShape>> original) {
		if (!BasinHeadLandingEvents.hasProps(mover.level())) {
			return original.call(level, mover, box);
		}
		return Iterables.concat(EntityMovementContacts.ordinaryShapes(mover.level(), mover, box),
				level.getBlockCollisions(mover, box));
	}

	@Inject(method = "isPlayerCollidingWithAnythingNew", at = @At("RETURN"), cancellable = true)
	private void yearEcho$validatePropCollisions(
			LevelReader level,
			AABB oldBox,
			double x, double y, double z,
			CallbackInfoReturnable<Boolean> result) {
		if (!result.getReturnValueZ() && BasinHeadLandingEvents.hasProps(player.level())) {
			AABB newBox = player.getBoundingBox().move(x - player.getX(), y - player.getY(), z - player.getZ());
			if (EntityMovementContacts.hasNewPropCollision(player, newBox, oldBox)) {
				result.setReturnValue(true);
			}
		}
	}
}
