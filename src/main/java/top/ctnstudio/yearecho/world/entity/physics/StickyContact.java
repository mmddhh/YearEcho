package top.ctnstudio.yearecho.world.entity.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

/**
 * 在常规反弹和分离处理之前，只选取最早发生的一次接触。
 */
class StickyContact {
	private static final double INSET = 1.0E-5;
	private final OrientedBox box;
	private final Vec3 travel;
	private double time = Double.POSITIVE_INFINITY;
	private Vec3 offset;
	private Vec3 normal;
	private @Nullable Entity target;
	private @Nullable AABB block;

	private StickyContact(OrientedBox box, Vec3 travel) {
		this.box = box;
		this.travel = travel;
	}

	static boolean attach(PhysicsPropEntity body, Vec3 travel) {
		OrientedBox box = EntityContactBoxes.at(body);
		StickyContact hit = new StickyContact(box, travel);
		AABB bounds = box.bounds().expandTowards(travel).inflate(INSET);
		for (var shape : PhysicsWorld.blocks(body.level(), body, bounds)) {
			for (AABB obstacle : shape.toAabbs()) {
				if (bounds.intersects(obstacle)) {
					hit.consider(OrientedBox.fromAabb(obstacle), null, obstacle);
				}
			}
		}
		for (Entity entity : PhysicsWorld.entities(body.level(), body, bounds, other -> canStick(body, other))) {
			for (OrientedBox part : EntityContactBoxes.at(entity).parts()) {
				hit.consider(part, entity, null);
			}
		}
		if (!Double.isFinite(hit.time)) {
			return false;
		}
		Vec3 start = body.position();
		body.setPos(start.add(hit.offset));
		Vec3 point = box.move(hit.offset).deepestContactPoint(hit.normal);
		if (hit.target != null ? body.attachToEntity(hit.target, point) : hit.attachBlock(body, point)) {
			return true;
		}
		body.setPos(start);
		return false;
	}

	private static boolean canStick(PhysicsPropEntity body, Entity other) {
		if (!other.isAlive() || other.isSpectator() || body.ignoresLaunchContact(other)
				|| body.isPassengerOfSameVehicle(other)) {
			return false;
		}
		if (other instanceof PhysicsPropEntity) {
			return EntityMovementContacts.canCollide(body, other);
		}
		return other instanceof PrimedTnt || other.isPickable() || body.canCollideWith(other);
	}

	private static double faceCoordinate(double value, int step, double min, double max) {
		if (step == 0) {
			return value;
		}
		return step > 0 ? max : min;
	}

	private void consider(OrientedBox other, @Nullable Entity entity, @Nullable AABB obstacle) {
		if (time == 0.0) {
			return;
		}
		Vec3 correction = box.minimumTranslationVector(other);
		if (correction != null && correction.lengthSqr() > 1.0E-14) {
			time = 0.0;
			normal = correction.normalize();
			offset = correction;
		} else {
			var impact = box.firstImpact(other, travel);
			if (impact == null || impact.time() >= time) {
				return;
			}
			time = impact.time();
			normal = impact.normal();
			offset = travel.scale(time);
		}
		target = entity;
		block = obstacle;
	}

	private boolean attachBlock(PhysicsPropEntity body, Vec3 point) {
		if (block == null) {
			return false;
		}

		Direction face = PhysicsWorld.nearest(normal);
		Vec3 inside = new Vec3(Mth.clamp(point.x, block.minX + INSET, block.maxX - INSET),
				Mth.clamp(point.y, block.minY + INSET, block.maxY - INSET),
				Mth.clamp(point.z, block.minZ + INSET, block.maxZ - INSET));
		Vec3 surface = new Vec3(faceCoordinate(inside.x, face.getStepX(), block.minX, block.maxX),
				faceCoordinate(inside.y, face.getStepY(), block.minY, block.maxY),
				faceCoordinate(inside.z, face.getStepZ(), block.minZ, block.maxZ));
		BlockPos pos = BlockPos.containing(inside);
		// 栅栏和墙的碰撞形状可能高出所在方块。
		return body.attachToBlock(pos, surface, face) || body.attachToBlock(pos.below(), surface, face);
	}
}
