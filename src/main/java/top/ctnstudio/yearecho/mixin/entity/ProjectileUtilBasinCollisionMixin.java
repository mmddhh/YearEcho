package top.ctnstudio.yearecho.mixin.entity;

import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

import java.util.function.Predicate;

@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilBasinCollisionMixin {
	@WrapMethod(method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;")
	private static @Nullable EntityHitResult yearEcho$pickBasin(
			Entity source,
			Vec3 start, Vec3 end,
			AABB search,
			Predicate<Entity> filter,
			double maxDistanceSqr,
			Operation<EntityHitResult> original) {
		EntityHitResult hit = original.call(source, start, end, search,
				filter.and(target -> !(target instanceof FlyingBasinEntity) && !(target instanceof BigRedFirecracker)), maxDistanceSqr);
		return yearEcho$nearestBasin(source.level(), source, start, end, search,
				filter.and(target -> !target.isPassengerOfSameVehicle(source)), maxDistanceSqr, hit);
	}

	@WrapMethod(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Lnet/minecraft/world/phys/EntityHitResult;")
	private static @Nullable EntityHitResult yearEcho$raycastBasin(
			Level level,
			Entity source,
			Vec3 start, Vec3 end,
			AABB search,
			Predicate<Entity> filter,
			Operation<EntityHitResult> original) {
		EntityHitResult hit = original.call(level, source, start, end, search,
				filter.and(target -> !(target instanceof FlyingBasinEntity) && !(target instanceof BigRedFirecracker)));
		return yearEcho$nearestBasin(level, source, start, end, search, filter, start.distanceToSqr(end), hit);
	}

	@WrapMethod(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;")
	private static @Nullable EntityHitResult yearEcho$raycastBasinWithMargin(
			Level level,
			Entity source,
			Vec3 start, Vec3 end,
			AABB search,
			Predicate<Entity> filter,
			float margin,
			Operation<EntityHitResult> original) {
		EntityHitResult hit = original.call(level, source, start, end, search,
				filter.and(target -> !(target instanceof FlyingBasinEntity) && !(target instanceof BigRedFirecracker)), margin);
		return yearEcho$nearestBasin(level, source, start, end, search, filter, start.distanceToSqr(end), hit);
	}

	@Unique
	private static @Nullable EntityHitResult yearEcho$nearestBasin(
			Level level,
			Entity source,
			Vec3 start, Vec3 end,
			AABB search,
			Predicate<Entity> filter,
			double maxDistanceSqr,
			@Nullable EntityHitResult closest) {
		double closestDistance = closest == null ? maxDistanceSqr : start.distanceToSqr(closest.getLocation());
		for (Entity basin : level.getEntities(source, search,
				target -> target instanceof FlyingBasinEntity && filter.test(target))) {
			var contact = EntityContactBoxes.clip(basin, start, end).orElse(null);
			if (contact == null) {
				continue;
			}
			double distance = start.distanceToSqr(contact.position());
			if (distance <= closestDistance) {
				closest = new EntityHitResult(basin, contact.position());
				closestDistance = distance;
			}
		}
		for (var red : BigRedFirecracker.near(level, search)) {
			if (red == source || !filter.test(red)) continue;
			var hit = red.hitSectionIndex(start, end);
			if (hit != null && start.distanceToSqr(hit.point()) <= closestDistance) {
				closest = new EntityHitResult(red, hit.point());
				closestDistance = start.distanceToSqr(hit.point());
			}
		}
		return closest;
	}
}
