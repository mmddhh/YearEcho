package top.ctnstudio.yearecho.util.collision;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.world.entity.physics.ISegmentedBody;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EntityContactBoxes {
	public static final double BROAD_PHASE_MARGIN = 1.0;
	private static final double MODEL_UNIT = 1.0 / 16.0;
	private static final double RIM_CENTER_Y = 5.4;

	public static OrientedBox previous(Entity entity) {
		return at(entity, 0.0F);
	}

	public static OrientedBox atOffset(Entity entity, Vec3 offset) {
		return at(entity, entity.position().add(offset), 1.0F);
	}

	public static OrientedBox at(Entity entity) {
		return at(entity, entity.position(), 1.0F);
	}

	public static OrientedBox at(Entity entity, float partialTick) {
		return at(entity, position(entity, partialTick), partialTick);
	}

	public static OrientedBox at(Entity entity, Vec3 position, float partialTick) {
		return shape(entity, position, partialTick, true);
	}

	// 粗筛与实体包围盒只需要外形，不展开盆壁、挂鞭或逐节碰撞盒。
	public static AABB bounds(Entity entity) {
		if (entity instanceof FlyingBasinEntity basin) {
			return basinShell(basin).bounds();
		}
		if (entity instanceof ISegmentedBody) {
			return entity.getBoundingBox();
		}

		return shape(entity, entity.position(), 1.0F, false).bounds();
	}

	private static OrientedBox shape(Entity entity, Vec3 position, float partialTick, boolean includeParts) {
		if (entity instanceof FlyingBasinEntity basin) {
			return basinBox(basin, position, partialTick, includeParts);
		}
		if (includeParts && entity instanceof ISegmentedBody segmented) {
			Vec3 offset = position.subtract(entity.position());
			var parts = new ArrayList<OrientedBox>(segmented.size());
			for (int i = 0; i < segmented.size(); i++) {
				parts.add(segmented.sectionBox(i, partialTick));
			}
			return OrientedBox.fromAabb(entity.getBoundingBox()).withParts(parts).move(offset);
		}
		if (entity instanceof IPhysicsBody prop) {
			AABB local = bodyBounds(prop);
			if (local != null) {
				Quaternionf rotation = rotation(prop, partialTick);
				Vec3 halfExtents = new Vec3(local.getXsize(), local.getYsize(), local.getZsize()).scale(0.5);
				Vec3 center = position.add(0.0, halfExtents.y, 0.0);
				OrientedBox body = orientedBox(center, halfExtents, rotation);
				return includeParts && entity instanceof FirecrackerChainEntity chain ? chainBox(chain, body) : body;
			}
		}
		AABB bounds = entity.getBoundingBox().move(position.subtract(entity.position()));
		return OrientedBox.fromAabb(bounds);
	}

	private static OrientedBox chainBox(FirecrackerChainEntity chain, OrientedBox body) {
		int sections = FirecrackerChainEntity.SECTIONS;
		int spent = chain.getPoppedCount() / FirecrackerChainEntity.PER_SECTION;
		Vec3 half = body.halfExtents().multiply(1, 1.0 / sections, 1);
		List<OrientedBox> parts = new ArrayList<>(sections);
		for (int i = 0; i < sections; i++) {
			Vec3 center = body.center().add(body.axisY().scale((2 * i + 1 - sections) * half.y));
			Vec3 size = i < spent ? new Vec3(0.02, half.y, 0.02) : half;
			parts.add(new OrientedBox(center, size, body.axisX(), body.axisY(), body.axisZ()));
		}
		return body.withParts(parts);
	}

	public static Quaternionf rotation(IPhysicsBody prop, float partialTick) {
		return prop.getPhysicsRotation(partialTick);
	}

	public static double pivotY(IPhysicsBody prop) {
		if (prop instanceof ISegmentedBody) {
			return 0;
		}
		if (prop instanceof FlyingBasinEntity basin) {
			return basinHeight(basin) * basinScale(basin) * MODEL_UNIT * 0.5;
		}
		AABB local = bodyBounds(prop);
		return local == null ? prop.getBbHeight() * 0.5 : local.getYsize() * 0.5;
	}

	public static float basinScale(FlyingBasinEntity basin) {
		return basin.isBucket() ? YearEchoEntityTypes.BUCKET_SCALE : 1.0F;
	}

	public static double basinOffsetZ(FlyingBasinEntity basin) {
		return basin.isBucket() ? YearEchoEntityTypes.BUCKET_OFFSET_Z : 0.0;
	}

	private static double basinHeight(FlyingBasinEntity basin) {
		return basin.isBucket() ? YearEchoEntityTypes.BUCKET_HEIGHT : YearEchoEntityTypes.BASIN_HEIGHT;
	}

	private static double bodyWidth(FlyingBasinEntity basin) {
		return basin.isBucket() ? YearEchoEntityTypes.BUCKET_WIDTH : YearEchoEntityTypes.BASIN_BODY_WIDTH;
	}

	// 颗粒位置以几何枢轴为基准，BodyMass 则对各个实际部件分别积分。
	public static Vec3 localBodyCenter(FlyingBasinEntity basin) {
		return new Vec3(0.0, pivotY(basin), basinOffsetZ(basin));
	}

	public static Vec3 worldBodyCenter(FlyingBasinEntity basin) {
		return localToWorldPosition(basin, localBodyCenter(basin), 1.0F);
	}

	public static Optional<ContactRayHit> clip(Entity entity, Vec3 start, Vec3 end) {
		return clip(at(entity), start, end);
	}

	public static Optional<ContactRayHit> clip(OrientedBox shape, Vec3 start, Vec3 end) {
		return clip(shape, start, end, 0);
	}

	public static Optional<ContactRayHit> clip(OrientedBox shape, Vec3 start, Vec3 end, double margin) {
		ContactRayHit nearest = null;
		double nearestDistance = Double.POSITIVE_INFINITY;
		for (OrientedBox part : shape.parts()) {
			Vec3 half = part.halfExtents().add(margin, margin, margin);
			AABB localBounds = new AABB(-half.x, -half.y, -half.z, half.x, half.y, half.z);
			Vec3 localStart = toLocal(part, start);
			Vec3 localEnd = toLocal(part, end);
			Vec3 localHit = localBounds.contains(localStart) ? localStart : localBounds.clip(localStart, localEnd).orElse(null);
			if (localHit == null) {
				continue;
			}
			double distance = localStart.distanceToSqr(localHit);
			if (distance >= nearestDistance) {
				continue;
			}
			double faceX = Math.abs(Math.abs(localHit.x) - half.x);
			double faceY = Math.abs(Math.abs(localHit.y) - half.y);
			double faceZ = Math.abs(Math.abs(localHit.z) - half.z);
			Vec3 normal = faceX <= faceY && faceX <= faceZ ? part.axisX().scale(Math.copySign(1.0, localHit.x))
					: faceY <= faceZ ? part.axisY().scale(Math.copySign(1.0, localHit.y))
					: part.axisZ().scale(Math.copySign(1.0, localHit.z));
			Vec3 worldHit = localHit == localStart ? start : part.center().add(part.axisX().scale(localHit.x))
					.add(part.axisY().scale(localHit.y)).add(part.axisZ().scale(localHit.z));
			nearest = new ContactRayHit(worldHit, normal);
			nearestDistance = distance;
		}
		return Optional.ofNullable(nearest);
	}

	private static Vec3 toLocal(OrientedBox part, Vec3 point) {
		Vec3 offset = point.subtract(part.center());
		return new Vec3(offset.dot(part.axisX()), offset.dot(part.axisY()), offset.dot(part.axisZ()));
	}

	public static OrientedBox basinShell(FlyingBasinEntity basin) {
		return basinBox(basin, basin.position(), 1.0F, false);
	}

	private static OrientedBox basinBox(FlyingBasinEntity basin, Vec3 position, float partialTick, boolean includeWalls) {
		double unit = MODEL_UNIT * basinScale(basin);
		double width = bodyWidth(basin);
		double height = basinHeight(basin);
		double outerHalf = (basin.isBucket() ? width : YearEchoEntityTypes.BASIN_WIDTH) * unit * 0.5;
		double pivot = height * unit * 0.5;
		double offsetZ = basinOffsetZ(basin);
		Quaternionf rotation = rotation(basin, partialTick);
		Vec3 axisX = axis(rotation, new Vector3f(1.0F, 0.0F, 0.0F));
		Vec3 axisY = axis(rotation, new Vector3f(0.0F, 1.0F, 0.0F));
		Vec3 axisZ = axis(rotation, new Vector3f(0.0F, 0.0F, 1.0F));
		Vec3 center = transformPosition(new Vec3(0.0, pivot, offsetZ), position, pivot, rotation);
		OrientedBox shell = new OrientedBox(center, new Vec3(outerHalf, pivot, outerHalf), axisX, axisY, axisZ);
		if (!includeWalls) {
			return shell;
		}
		double bodyHalf = width * unit * 0.5;
		List<OrientedBox> parts = new ArrayList<>(basin.isBucket() ? 5 : 9);
		parts.add(new OrientedBox(center.add(axisY.scale(unit * 0.5 - pivot)),
				new Vec3(bodyHalf, unit * 0.5, bodyHalf), axisX, axisY, axisZ));
		addRing(parts, shell, unit * 0.5, bodyHalf, bodyHalf - unit, pivot - unit * 0.5);
		if (!basin.isBucket()) {
			// 14×14 的边沿只有最外一圈像素不透明，碰撞区域要留出中间的开口。
			addRing(parts, shell, RIM_CENTER_Y * unit - pivot, outerHalf, bodyHalf, unit * 0.5);
		}
		return shell.withParts(parts);
	}

	private static void addRing(List<OrientedBox> parts, OrientedBox shell, double offsetY,
	                            double outerHalf, double innerHalf, double halfHeight) {
		Vec3 x = shell.axisX(), y = shell.axisY(), z = shell.axisZ();
		Vec3 center = shell.center().add(y.scale(offsetY));
		double offset = (outerHalf + innerHalf) * 0.5;
		double thickness = (outerHalf - innerHalf) * 0.5;
		Vec3 end = new Vec3(outerHalf, halfHeight, thickness);
		Vec3 side = new Vec3(thickness, halfHeight, innerHalf);
		parts.add(new OrientedBox(center.add(z.scale(-offset)), end, x, y, z));
		parts.add(new OrientedBox(center.add(z.scale(offset)), end, x, y, z));
		parts.add(new OrientedBox(center.add(x.scale(-offset)), side, x, y, z));
		parts.add(new OrientedBox(center.add(x.scale(offset)), side, x, y, z));
	}

	public static <Body extends Entity & IPhysicsBody> Vec3 localToWorldPosition(Body prop, Vec3 local, float partialTick) {
		return transformPosition(local, position(prop, partialTick), pivotY(prop), rotation(prop, partialTick));
	}

	public static Vec3 localToWorldVector(IPhysicsBody prop, Vec3 local, float partialTick) {
		return axis(rotation(prop, partialTick), new Vector3f((float) local.x, (float) local.y, (float) local.z));
	}

	private static Vec3 transformPosition(Vec3 local, Vec3 position, double pivotY, Quaternionf rotation) {
		Vec3 relative = axis(rotation, new Vector3f((float) local.x, (float) (local.y - pivotY), (float) local.z));
		return position.add(0.0, pivotY, 0.0).add(relative);
	}

	private static Vec3 position(Entity entity, float partialTick) {
		return new Vec3(entity.xo, entity.yo, entity.zo).lerp(entity.position(), partialTick);
	}

	private static AABB bodyBounds(IPhysicsBody prop) {
		if (prop instanceof ThrownFirecracker thrown) {
			return thrown.isLarge() ? YearEchoEntityTypes.BIG_FIRECRACKER_BOUNDS
					: YearEchoEntityTypes.FIRECRACKER_NORMAL_BOUNDS;
		}
		if (prop instanceof FirecrackerChainEntity firework) {
			return firework.localContactBounds();
		}
		if (prop instanceof FireworkTubeEntity carrier) {
			return carrier.isLongTube() ? YearEchoEntityTypes.FIREWORK_TUBE_LONG_BOUNDS : carrier.isRocket()
							? YearEchoEntityTypes.FIREWORK_ROCKET_BOUNDS : YearEchoEntityTypes.FIREWORK_TUBE_NORMAL_BOUNDS;
		}
		if (prop instanceof TwoStageFirecrackerEntity ignored) {
			return YearEchoEntityTypes.FIRECRACKER_TWO_STAGE_BOUNDS;
		}
		if (prop instanceof LargeFireworkTubeEntity ignored) {
			return YearEchoEntityTypes.FIREWORK_TUBE_LARGE_BOUNDS;
		}
		if (prop instanceof PhysicsItemEntity ignored) {
			return YearEchoEntityTypes.PHYSICS_ITEM_BOUNDS;
		}
		return null;
	}

	private static OrientedBox orientedBox(Vec3 center, Vec3 halfExtents, Quaternionf rotation) {
		return new OrientedBox(center, halfExtents, axis(rotation, new Vector3f(1.0F, 0.0F, 0.0F)),
				axis(rotation, new Vector3f(0.0F, 1.0F, 0.0F)), axis(rotation, new Vector3f(0.0F, 0.0F, 1.0F)));
	}

	private static Vec3 axis(Quaternionf rotation, Vector3f axis) {
		rotation.transform(axis);
		return new Vec3(axis.x, axis.y, axis.z);
	}

	public static class ContactRayHit {
		private final Vec3 position;
		private final Vec3 normal;

		private ContactRayHit(Vec3 position, Vec3 normal) {
			this.position = position;
			this.normal = normal;
		}

		public Vec3 position() {
			return position;
		}

		public Vec3 normal() {
			return normal;
		}
	}
}
