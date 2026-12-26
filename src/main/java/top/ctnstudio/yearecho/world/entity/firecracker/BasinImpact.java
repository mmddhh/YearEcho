package top.ctnstudio.yearecho.world.entity.firecracker;

import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.world.entity.physics.BodyMass;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

class BasinImpact {
	private static final double IMPACT_CONTACT_PROBE = 0.001;
	private static final double PLAYER_STRIKE_SPIN_FACTOR = 0.30;

	static Vec3 impactContactDirection(
			OrientedBox start, OrientedBox end,
			OrientedBox targetStart, OrientedBox targetEnd,
			Vec3 targetMovement) {
		double hit = start.sweep(end, targetStart, targetEnd);
		if (!Double.isFinite(hit)) {
			return Vec3.ZERO;
		}

		Vec3 relativeMovement = end.center().subtract(start.center()).subtract(targetMovement);
		Vec3 atImpact = relativeMovement.scale(hit);
		Vec3 probe = atImpact.add(relativeMovement.normalize().scale(IMPACT_CONTACT_PROBE));
		Vec3 separation = start.move(probe).minimumTranslationVector(targetStart);
		if (separation != null) {
			return separation.normalize().scale(-1.0);
		}

		return targetStart.center().subtract(start.center()).subtract(atImpact).normalize();
	}

	static Vec3 strikeAngularVelocityDegrees(OrientedBox body, Vec3 hitPosition, Vec3 strikeVelocity) {
		BodyMass mass = new BodyMass(body);
		Vec3 impulse = strikeVelocity.scale(PLAYER_STRIKE_SPIN_FACTOR / mass.inverseMass);
		Vec3 torque = hitPosition.subtract(mass.center).cross(impulse);
		return mass.angularResponse(body, torque).scale(180.0 / Math.PI);
	}
}
