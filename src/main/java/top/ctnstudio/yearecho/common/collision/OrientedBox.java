package top.ctnstudio.yearecho.common.collision;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.List;

public class OrientedBox {
	private static final Vec3 AXIS_X = new Vec3(1.0, 0.0, 0.0);
	private static final Vec3 AXIS_Y = new Vec3(0.0, 1.0, 0.0);
	private static final Vec3 AXIS_Z = new Vec3(0.0, 0.0, 1.0);

	private static final Vec3[] WORLD_AXES = {AXIS_X, AXIS_Y, AXIS_Z};
	private static final double BASIS_TOLERANCE = 1.0E-6;
	private static final double EXTENT_TOLERANCE = 1.0E-7;
	private static final double MIN_AXIS_LENGTH_SQUARED = 1.0E-24;
	private static final double MTV_SKIN = 1.0E-4;
	private static final double UPWARD_NORMAL_THRESHOLD = 0.7;
	private static final double UPWARD_PREFERENCE_MARGIN = 0.02;
	private static final double EDGE_AXIS_BIAS = 1.0E-5;
	private static final double CONTACT_POINT_TOLERANCE = 0.02;
	private static final double MAX_ROTATION_STEP = Math.toRadians(5.0);

	private final Vec3 center;
	private final Vec3 halfExtents;
	private final Vec3[] axes;
	private final List<OrientedBox> parts;
	private @Nullable AABB cachedBounds;

	public OrientedBox(Vec3 center, Vec3 halfExtents, Vec3 axisX, Vec3 axisY, Vec3 axisZ) {
		this(center, halfExtents, axisX, axisY, axisZ, List.of());
	}

	private OrientedBox(Vec3 center, Vec3 halfExtents, Vec3 axisX, Vec3 axisY, Vec3 axisZ, List<OrientedBox> parts) {
		if (!isFinite(center) || !validExtents(halfExtents)) {
			throw new IllegalArgumentException("Expected a finite center and non-negative finite half extents");
		}
		if (!orthonormal(axisX, axisY, axisZ)) {
			throw new IllegalArgumentException("Expected three orthonormal axes");
		}
		this.center = center;
		this.halfExtents = halfExtents;
		this.axes = axisX == AXIS_X && axisY == AXIS_Y && axisZ == AXIS_Z
				? WORLD_AXES : new Vec3[]{axisX, axisY, axisZ};
		this.parts = parts;
	}

	public static OrientedBox fromAabb(AABB aabb) {
		return new OrientedBox(aabb.getCenter(),
				new Vec3(aabb.getXsize() * 0.5, aabb.getYsize() * 0.5, aabb.getZsize() * 0.5),
				AXIS_X, AXIS_Y, AXIS_Z);
	}

	private static Vec3 orientPushAxis(Vec3 unitAxis, Vec3 centerDelta) {
		double signed = centerDelta.dot(unitAxis);
		if (signed < -1.0E-9) {
			return unitAxis.scale(-1.0);
		}
		if (Math.abs(signed) <= 1.0E-9 && unitAxis.y < 0.0) {
			return unitAxis.scale(-1.0);
		}
		return unitAxis;
	}

	private static double rotationDistance(Quaterniond first, Quaterniond second) {
		double cosine = first.x * second.x + first.y * second.y + first.z * second.z + first.w * second.w;
		return 2.0 * Math.acos(Math.min(1.0, Math.abs(cosine)));
	}

	private static Vec3 toVec3(Vector3d vector) {
		return new Vec3(vector.x, vector.y, vector.z);
	}

	private static boolean validExtents(Vec3 half) {
		return isFinite(half) && half.x >= 0 && half.y >= 0 && half.z >= 0;
	}

	private static boolean orthonormal(Vec3 x, Vec3 y, Vec3 z) {
		if (!isUnit(x) || !isUnit(y) || !isUnit(z)) {
			return false;
		}

		return Math.abs(x.dot(y)) <= BASIS_TOLERANCE && Math.abs(x.dot(z)) <= BASIS_TOLERANCE
				&& Math.abs(y.dot(z)) <= BASIS_TOLERANCE;
	}

	private static boolean isUnit(Vec3 axis) {
		return Math.abs(axis.lengthSqr() - 1.0) <= BASIS_TOLERANCE;
	}

	private static boolean isFinite(Vec3 vector) {
		return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
	}

	public OrientedBox withParts(List<OrientedBox> parts) {
		return new OrientedBox(center, halfExtents, axisX(), axisY(), axisZ(), List.copyOf(parts));
	}

	public boolean isHollow() {
		return !parts.isEmpty();
	}

	public List<OrientedBox> parts() {
		return isHollow() ? parts : List.of(this);
	}

	public OrientedBox move(Vec3 offset) {
		if (offset.lengthSqr() == 0.0) {
			return this;
		}
		List<OrientedBox> moved = isHollow() ? parts.stream().map(part -> part.move(offset)).toList() : parts;
		return new OrientedBox(center.add(offset), halfExtents, axisX(), axisY(), axisZ(), moved);
	}

	public Vec3 center() {
		return center;
	}

	public Vec3 halfExtents() {
		return halfExtents;
	}

	public Vec3 axisX() {
		return axes[0];
	}

	public Vec3 axisY() {
		return axes[1];
	}

	public Vec3 axisZ() {
		return axes[2];
	}

	public AABB bounds() {
		if (cachedBounds == null) {
			double radiusX = projectedRadius(AXIS_X);
			double radiusY = projectedRadius(AXIS_Y);
			double radiusZ = projectedRadius(AXIS_Z);
			cachedBounds = new AABB(center.x - radiusX, center.y - radiusY, center.z - radiusZ,
					center.x + radiusX, center.y + radiusY, center.z + radiusZ);
		}
		return cachedBounds;
	}

	public boolean intersects(OrientedBox target) {
		return sweep(target, Vec3.ZERO) == 0.0;
	}

	public @Nullable Vec3 minimumTranslationVector(OrientedBox other) {
		if (isHollow() || other.isHollow()) {
			return separateParts(other);
		}
		Vec3 centerDelta = center.subtract(other.center);
		double bestOverlap = Double.POSITIVE_INFINITY;
		Vec3 bestAxis = null;
		double bestUpOverlap = Double.POSITIVE_INFINITY;
		Vec3 bestUpAxis = null;

		for (int candidate = 0; candidate < 15; candidate++) {
			Vec3 axis;
			double bias = 0;
			if (candidate < 6) {
				axis = candidate < 3 ? axes[candidate] : other.axes[candidate - 3];
			} else {
				Vec3 cross = axes[(candidate - 6) / 3].cross(other.axes[candidate % 3]);
				double lengthSquared = cross.lengthSqr();
				if (lengthSquared <= MIN_AXIS_LENGTH_SQUARED) {
					continue;
				}
				axis = cross.scale(1.0 / Math.sqrt(lengthSquared));
				bias = EDGE_AXIS_BIAS;
			}
			double overlap = overlapOnUnitAxis(other, centerDelta, axis);
			if (overlap <= 0.0) {
				return null;
			}
			Vec3 pushDir = orientPushAxis(axis, centerDelta);
			if (overlap < bestOverlap - bias) {
				bestOverlap = overlap;
				bestAxis = pushDir;
			}
			if (pushDir.y > UPWARD_NORMAL_THRESHOLD && overlap < bestUpOverlap - bias) {
				bestUpOverlap = overlap;
				bestUpAxis = pushDir;
			}
		}
		if (bestAxis == null) {
			return null;
		}
		if (bestUpAxis != null && bestUpOverlap <= bestOverlap + UPWARD_PREFERENCE_MARGIN) {
			return bestUpAxis.scale(bestUpOverlap + MTV_SKIN);
		}
		return bestAxis.scale(bestOverlap + MTV_SKIN);
	}

	// 同时触底和触壁时，每次在已修正的位置重新选择接触面。
	private @Nullable Vec3 separateParts(OrientedBox other) {
		Vec3 first = deepestPartCorrection(other);
		if (first == null) {
			return null;
		}

		Vec3 total = first;
		for (int pass = 1; pass < 8; pass++) {
			Vec3 next = move(total).deepestPartCorrection(other);
			if (next == null) {
				return total;
			}
			Vec3 candidate = total.add(next);
			// 对向夹持时避免累加相互抵消的位移，交由外层物理求解器继续处理。
			if (candidate.lengthSqr() <= total.lengthSqr() && next.dot(total) < 0) {
				return first;
			}
			total = candidate;
		}
		return total;
	}

	private @Nullable Vec3 deepestPartCorrection(OrientedBox other) {
		Vec3 correction = null;
		for (OrientedBox part : parts()) {
			for (OrientedBox target : other.parts()) {
				Vec3 overlap = part.minimumTranslationVector(target);
				if (overlap != null && (correction == null || overlap.lengthSqr() > correction.lengthSqr())) {
					correction = overlap;
				}
			}
		}
		return correction;
	}

	public Vec3 sharedContactPoint(OrientedBox other, Vec3 pushOutNormal) {
		double alignment = faceAlignment(pushOutNormal) - other.faceAlignment(pushOutNormal);
		if (alignment > BASIS_TOLERANCE) {
			return other.deepestContactPoint(pushOutNormal.scale(-1.0));
		}
		Vec3 point = deepestContactPoint(pushOutNormal);
		if (alignment < -BASIS_TOLERANCE) {
			return point;
		}
		return point.lerp(other.deepestContactPoint(pushOutNormal.scale(-1.0)), 0.5);
	}

	private double faceAlignment(Vec3 normal) {
		return Math.max(Math.abs(normal.dot(axisX())),
				Math.max(Math.abs(normal.dot(axisY())), Math.abs(normal.dot(axisZ()))));
	}

	public Vec3 deepestContactPoint(Vec3 pushOutNormal) {
		double lenSqr = pushOutNormal.lengthSqr();
		if (lenSqr <= MIN_AXIS_LENGTH_SQUARED) {
			return center;
		}
		Vec3 normal = pushOutNormal.scale(1.0 / Math.sqrt(lenSqr));
		double minProjection = -projectedRadius(normal);
		Vec3 extentX = axes[0].scale(halfExtents.x);
		Vec3 extentY = axes[1].scale(halfExtents.y);
		Vec3 extentZ = axes[2].scale(halfExtents.z);

		double sumX = 0.0;
		double sumY = 0.0;
		double sumZ = 0.0;
		double totalWeight = 0.0;
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sy = -1; sy <= 1; sy += 2) {
				for (int sz = -1; sz <= 1; sz += 2) {
					double rx = extentX.x * sx + extentY.x * sy + extentZ.x * sz;
					double ry = extentX.y * sx + extentY.y * sy + extentZ.y * sz;
					double rz = extentX.z * sx + extentY.z * sy + extentZ.z * sz;
					double projection = rx * normal.x + ry * normal.y + rz * normal.z;
					double weight = 1.0 - (projection - minProjection) / CONTACT_POINT_TOLERANCE;
					if (weight > 0.0) {
						sumX += rx * weight;
						sumY += ry * weight;
						sumZ += rz * weight;
						totalWeight += weight;
					}
				}
			}
		}
		if (totalWeight == 0.0) {
			return center;
		}
		return center.add(sumX / totalWeight, sumY / totalWeight, sumZ / totalWeight);
	}

	private double overlapOnUnitAxis(OrientedBox other, Vec3 centerDelta, Vec3 unitAxis) {
		double radiusSum = projectedRadius(unitAxis) + other.projectedRadius(unitAxis);
		return radiusSum - Math.abs(centerDelta.dot(unitAxis));
	}

	public @Nullable Impact firstImpact(OrientedBox target, Vec3 travel) {
		Impact best = null;
		var interval = new SweepInterval(true);
		for (OrientedBox part : parts()) {
			for (OrientedBox obstacle : target.parts()) {
				interval.reset();
				double time = part.sweepInterval(obstacle, travel, interval);
				if (time < -1.0E-8 || time > 1.0 || interval.exit <= 0.0) {
					continue;
				}
				if (best != null && time >= best.time()) {
					continue;
				}

				best = new Impact(Math.max(0.0, time), interval.normal());
			}
		}
		return best;
	}

	private double sweepInterval(OrientedBox target, Vec3 relativeDisplacement, SweepInterval overlapTime) {
		Vec3 separation = target.center.subtract(center);
		for (Vec3 axis : axes) {
			if (clipAxis(target, separation, relativeDisplacement, axis, overlapTime)) {
				return Double.POSITIVE_INFINITY;
			}
		}
		// 两个轴对齐盒的另外三个面轴和非零叉积轴都与已检查的轴平行。
		if (axes == WORLD_AXES && target.axes == WORLD_AXES) {
			return overlapTime.entry;
		}

		for (Vec3 axis : target.axes) {
			if (clipAxis(target, separation, relativeDisplacement, axis, overlapTime)) {
				return Double.POSITIVE_INFINITY;
			}
		}
		for (Vec3 axis : axes) {
			for (Vec3 targetAxis : target.axes) {
				Vec3 cross = axis.cross(targetAxis);
				if (cross.lengthSqr() > MIN_AXIS_LENGTH_SQUARED
						&& clipAxis(target, separation, relativeDisplacement, cross, overlapTime)) {
					return Double.POSITIVE_INFINITY;
				}
			}
		}
		return overlapTime.entry;
	}

	public double sweep(OrientedBox target, Vec3 relativeDisplacement) {
		if (!isFinite(relativeDisplacement)) {
			throw new IllegalArgumentException("Expected finite relative displacement");
		}
		if (isHollow() || target.isHollow()) {
			double earliest = Double.POSITIVE_INFINITY;
			for (OrientedBox part : parts()) {
				for (OrientedBox targetPart : target.parts()) {
					earliest = Math.min(earliest, part.sweep(targetPart, relativeDisplacement));
					if (earliest == 0.0) {
						return 0.0;
					}
				}
			}
			return earliest;
		}
		return sweepInterval(target, relativeDisplacement, new SweepInterval(false));
	}

	public double sweep(OrientedBox end, OrientedBox targetStart, OrientedBox targetEnd) {
		if (!sameExtents(end) || !targetStart.sameExtents(targetEnd)) {
			throw new IllegalArgumentException("Each box must keep the same half extents during the sweep");
		}
		Vec3 movement = end.center.subtract(center);
		Vec3 targetMovement = targetEnd.center.subtract(targetStart.center);
		Vec3 relativeMovement = movement.subtract(targetMovement);
		if (sameBasis(end) && targetStart.sameBasis(targetEnd)) {
			return sweep(targetStart, relativeMovement);
		}
		if (intersects(targetStart)) {
			return 0.0;
		}
		Quaterniond startRotation = rotation();
		Quaterniond endRotation = end.rotation();
		Quaterniond targetStartRotation = targetStart.rotation();
		Quaterniond targetEndRotation = targetEnd.rotation();
		double angle = Math.max(rotationDistance(startRotation, endRotation),
				rotationDistance(targetStartRotation, targetEndRotation));
		int steps = Math.max(1, (int) Math.ceil(angle / MAX_ROTATION_STEP));
		Vec3 stepDisplacement = relativeMovement.scale(1.0 / steps);
		Quaterniond sampledRotation = new Quaterniond();
		Vector3d axis = new Vector3d();
		for (int step = 0; step < steps; step++) {
			double from = (double) step / steps;
			double midpoint = (step + 0.5) / steps;
			startRotation.slerp(endRotation, midpoint, sampledRotation);
			OrientedBox sampled = atRotation(center.add(movement.scale(from)), sampledRotation, axis);
			targetStartRotation.slerp(targetEndRotation, midpoint, sampledRotation);
			OrientedBox sampledTarget = targetStart.atRotation(
					targetStart.center.add(targetMovement.scale(from)), sampledRotation, axis);
			double hit = sampled.sweep(sampledTarget, stepDisplacement);
			if (hit != Double.POSITIVE_INFINITY) {
				return (step + hit) / steps;
			}
		}
		return end.intersects(targetEnd) ? 1.0 : Double.POSITIVE_INFINITY;
	}

	private boolean clipAxis(OrientedBox target, Vec3 separation, Vec3 displacement, Vec3 axis, SweepInterval interval) {
		double radius = projectedRadius(axis) + target.projectedRadius(axis);
		return interval.separated(separation.dot(axis), radius, displacement.dot(axis), axis);
	}

	public double projectedRadius(Vec3 axis) {
		return halfExtents.x * Math.abs(axis.dot(axisX()))
				+ halfExtents.y * Math.abs(axis.dot(axisY()))
				+ halfExtents.z * Math.abs(axis.dot(axisZ()));
	}

	private boolean sameBasis(OrientedBox other) {
		return axisX().equals(other.axisX()) && axisY().equals(other.axisY()) && axisZ().equals(other.axisZ());
	}

	private boolean sameExtents(OrientedBox other) {
		return Math.abs(halfExtents.x - other.halfExtents.x) <= EXTENT_TOLERANCE
				&& Math.abs(halfExtents.y - other.halfExtents.y) <= EXTENT_TOLERANCE
				&& Math.abs(halfExtents.z - other.halfExtents.z) <= EXTENT_TOLERANCE;
	}

	private Quaterniond rotation() {
		Vec3 axisX = axisX();
		Vec3 axisY = axisY();
		Vec3 axisZ = axisZ();
		if (axisX.cross(axisY).dot(axisZ) < 0.0) {
			axisZ = axisZ.scale(-1.0);
		}
		return new Quaterniond().setFromNormalized(new Matrix3d(
				axisX.x, axisX.y, axisX.z, axisY.x, axisY.y, axisY.z, axisZ.x, axisZ.y, axisZ.z)).normalize();
	}

	private OrientedBox atRotation(Vec3 position, Quaterniond rotation, Vector3d axis) {
		Vec3 nextX = toVec3(rotation.transform(1.0, 0.0, 0.0, axis));
		Vec3 nextY = toVec3(rotation.transform(0.0, 1.0, 0.0, axis));
		Vec3 nextZ = toVec3(rotation.transform(0.0, 0.0, 1.0, axis));
		if (!isHollow()) {
			return new OrientedBox(position, halfExtents, nextX, nextY, nextZ);
		}
		List<OrientedBox> rotatedParts = parts.stream().map(part -> {
			Vec3 offset = part.center.subtract(center);
			Vec3 partPosition = position.add(nextX.scale(offset.dot(axisX())))
					.add(nextY.scale(offset.dot(axisY()))).add(nextZ.scale(offset.dot(axisZ())));
			return new OrientedBox(partPosition, part.halfExtents, nextX, nextY, nextZ);
		}).toList();
		return new OrientedBox(position, halfExtents, nextX, nextY, nextZ, rotatedParts);
	}

	private static class SweepInterval {
		// 接触检测允许初始重叠，求首次撞击时则需保留负的进入时间与法线。
		private final boolean trackImpact;
		private double entry;
		private double exit;
		private Vec3 axis;
		private double speed;

		SweepInterval(boolean trackImpact) {
			this.trackImpact = trackImpact;
			reset();
		}

		void reset() {
			entry = trackImpact ? Double.NEGATIVE_INFINITY : 0.0;
			exit = 1.0;
		}

		boolean separated(double distance, double radius, double velocity, Vec3 direction) {
			if (Math.abs(velocity) < 1.0E-14) {
				return trackImpact ? Math.abs(distance) >= radius - 1.0E-12 : Math.abs(distance) > radius;
			}
			double first = (distance - radius) / velocity;
			double last = (distance + radius) / velocity;
			double start = Math.min(first, last);
			if (trackImpact && start > entry) {
				axis = direction;
				speed = velocity;
			}
			entry = Math.max(entry, start);
			exit = Math.min(exit, Math.max(first, last));
			return !(entry <= exit);
		}

		Vec3 normal() {
			return axis.scale(-Math.copySign(1.0 / axis.length(), speed));
		}
	}

	public record Impact(double time, Vec3 normal) {
	}
}
