package top.ctnstudio.yearecho.world.entity.physics;

import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.api.physics.PhysicsMaterial;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

/**
 * 按道具模型中轴向对齐、互不重叠的部件计算质量属性。
 */
public class BodyMass {
	public final Vec3 center;
	public final double inverseMass;
	public final Vec3 inverseInertia;

	public BodyMass(OrientedBox shape) {
		this(shape, PhysicsMaterial.DEFAULT);
	}

	public BodyMass(OrientedBox shape, PhysicsMaterial material) {
		if (!shape.isHollow()) {
			center = shape.center();
			inverseMass = inverseMass(volume(shape), material);
			Vec3 half = shape.halfExtents();
			Vec3 variance = half.multiply(half).scale(1.0 / 3.0);
			inverseInertia = inverseMoments(diagonal(variance));
			return;
		}

		var parts = shape.parts();
		Vec3 offset = Vec3.ZERO;
		double volume = 0;
		for (OrientedBox part : parts) {
			double weight = volume(part);
			offset = offset.add(part.center().subtract(shape.center()).scale(weight));
			volume += weight;
		}
		// 积分时排除中空部分，同时保持原有的质量尺度。
		center = shape.center().add(offset.scale(1.0 / volume));
		inverseMass = inverseMass(volume, material);
		Vec3 moment = Vec3.ZERO;
		for (OrientedBox part : parts) {
			Vec3 half = part.halfExtents();
			Vec3 arm = part.center().subtract(center);
			Vec3 local = new Vec3(arm.dot(shape.axisX()), arm.dot(shape.axisY()), arm.dot(shape.axisZ()));
			Vec3 variance = half.multiply(half).scale(1.0 / 3.0).add(local.multiply(local));
			moment = moment.add(diagonal(variance).scale(volume(part) / volume));
		}
		inverseInertia = inverseMoments(moment);
	}

	private static double inverseMass(double volume, PhysicsMaterial material) {
		if (!(volume > 0) || !Double.isFinite(volume)) {
			throw new IllegalArgumentException("Invalid body volume");
		}
		return 1.0 / Math.max(0.25, Math.min(6.0, volume * material.density()));
	}

	private static Vec3 diagonal(Vec3 variance) {
		return new Vec3(variance.y + variance.z, variance.x + variance.z, variance.x + variance.y);
	}

	private Vec3 inverseMoments(Vec3 moment) {
		return new Vec3(inverseMass / moment.x, inverseMass / moment.y, inverseMass / moment.z);
	}

	private static double volume(OrientedBox part) {
		Vec3 half = part.halfExtents();
		return 8.0 * half.x * half.y * half.z;
	}

	public double inverseEffectiveMass(OrientedBox shape, Vec3 arm, Vec3 axis) {
		Vec3 lever = arm.cross(axis);
		return inverseMass + lever.dot(angularResponse(shape, lever));
	}

	public Vec3 angularResponse(OrientedBox shape, Vec3 torque) {
		return shape.axisX().scale(torque.dot(shape.axisX()) * inverseInertia.x)
				.add(shape.axisY().scale(torque.dot(shape.axisY()) * inverseInertia.y))
				.add(shape.axisZ().scale(torque.dot(shape.axisZ()) * inverseInertia.z));
	}
}
