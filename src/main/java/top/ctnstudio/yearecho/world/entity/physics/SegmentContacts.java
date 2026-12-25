package top.ctnstudio.yearecho.world.entity.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.api.physics.PhysicsMaterial;
import top.ctnstudio.yearecho.server.physics.EntityMotion;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

import java.util.LinkedHashSet;
import java.util.List;

/** 分节体与已完成本刻积分的刚体之间的接触，不把各节加入刚体岛。 */
public class SegmentContacts {
	private static boolean collidable(Entity entity) {
		return !entity.isPassenger() && entity.isAlive() && (entity instanceof PhysicsItemEntity
				|| entity instanceof PhysicsPropEntity prop && prop.participatesInObbContact());
	}

	public static void resolve(ServerLevel level, ISegmentedBody body, AABB bounds) {
		AABB area = bounds.inflate(EntityContactBoxes.BROAD_PHASE_MARGIN);
		var candidates = new LinkedHashSet<>(EntityMotion.movingThrough(level, area));
		candidates.removeIf(entity -> !collidable(entity));
		if (!body.isPhysicsSleeping()) {
			candidates.addAll(PhysicsWorld.entities(level, (Entity) null, area, SegmentContacts::collidable));
		}
		boolean changed = false;
		for (var entity : candidates) {
			OrientedBox shape = EntityContactBoxes.at(entity);
			var start = EntityMotion.startBox(level, entity, shape);
			Vec3 motion = start == null ? Vec3.ZERO : shape.center().subtract(start.center());
			AABB swept = shape.bounds().expandTowards(motion.reverse());
			if (!swept.intersects(area)) {
				continue;
			}
			PhysicsMaterial material = entity instanceof PhysicsPropEntity prop ? prop.physicsMaterial() : PhysicsMaterial.DEFAULT;
			BodyMass mass = new BodyMass(shape, material);
			for (int i = 0; i < body.size(); i++) {
				if (!body.sectionMayIntersect(i, swept)) {
					continue;
				}
				var section = body.sectionBox(i, 1);
				Vec3 travel = body.sectionTravel(i);
				if (!section.bounds().expandTowards(travel.reverse()).intersects(swept)) {
					continue;
				}
				changed |= contact(body, i, section, travel.subtract(motion), entity, shape, mass, material);
			}
		}
		if (changed) {
			body.finishContacts();
		}
	}

	private static boolean contact(ISegmentedBody body, int i, OrientedBox section, Vec3 relativeTravel,
	                            Entity entity, OrientedBox shape, BodyMass mass, PhysicsMaterial material) {
		// 用刚体末帧作参考系，扫过中空盆壁时只取最早命中的实体面。
		var impact = section.move(relativeTravel.reverse()).firstImpact(shape, relativeTravel);
		Vec3 correction = section.minimumTranslationVector(shape);
		if (impact != null && impact.time() < 1) {
			double penetration = -relativeTravel.dot(impact.normal()) * (1 - impact.time());
			if (penetration > 0) {
				correction = impact.normal().scale(penetration);
			}
		}
		if (correction == null || correction.lengthSqr() < 1E-12) {
			return false;
		}
		Vec3 normal = correction.scale(1 / correction.length());
		Vec3 point = section.center().add(correction).subtract(normal.scale(section.projectedRadius(normal)));
		Vec3 arm = point.subtract(mass.center);
		boolean movable = !(entity instanceof PhysicsPropEntity prop) || prop.ropeMovable();
		double inverse = body.inverseMass(i);
		if (!movable && inverse == 0) {
			return false;
		}
		Vec3 surface = entity instanceof PhysicsPropEntity prop ? prop.velocityAt(point)
				: ((PhysicsItemEntity) entity).velocityAtOffset(arm);
		Vec3 relative = body.sectionVelocity(i).subtract(surface);
		double closing = -relative.dot(normal);
		Vec3 impulse = Vec3.ZERO;
		if (closing > 1E-5) {
			double response = inverse + (movable ? mass.inverseEffectiveMass(shape, arm, normal) : 0);
			double strength = closing * (1 + material.restitution()) / response;
			impulse = normal.scale(strength);
			Vec3 slip = relative.add(normal.scale(closing));
			if (slip.lengthSqr() > 1E-10) {
				Vec3 tangent = slip.normalize();
				double tangentResponse = inverse + (movable ? mass.inverseEffectiveMass(shape, arm, tangent) : 0);
				double friction = Math.min(slip.length() / tangentResponse, strength * material.dynamicFriction());
				impulse = impulse.subtract(tangent.scale(friction));
			}
		}
		if (movable && impulse.lengthSqr() > 0) {
			if (entity instanceof PhysicsPropEntity prop) {
				prop.applyImpulseAt(point, impulse.reverse());
			}
			else {
				((PhysicsItemEntity) entity).applyContactImpulse(shape, mass, arm, impulse.reverse());
			}
		}
		Vec3 separation = PhysicsPropEntity.limitLength(correction, PhysicsPropEntity.MAX_CONTACT_SEPARATION);
		if (inverse > 0) {
			body.applyContact(i, separation, impulse);
			return true;
		}
		if (entity instanceof PhysicsPropEntity prop) {
			prop.separateContact(separation.reverse(), shape);
		}
		else {
			entity.setPos(entity.position().add(Entity.collideBoundingBox(entity, separation.reverse(),
				entity.getBoundingBox(), entity.level(), List.of())));
		}
		return false;
	}
}
