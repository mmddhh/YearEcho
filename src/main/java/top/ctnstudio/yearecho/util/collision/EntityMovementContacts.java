package top.ctnstudio.yearecho.util.collision;

import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.server.physics.BasinContacts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class EntityMovementContacts {
	private static final double EPSILON = 1.0E-7;
	private static final double PACKET_INSET = 1.0E-5F;
	private static final double FOOT_TOLERANCE = 1.0 / 64;
	private static final double UPWARD_SLOPE_RATIO = 0.5;
	private static final int MAX_SLIDE_ITERATIONS = 3;

	public static List<VoxelShape> ordinaryShapes(Level level, Entity mover, AABB box) {
		if (mover instanceof PhysicsPropEntity || box.getSize() < EPSILON) {
			return List.of();
		}

		var targets = PhysicsWorld.entities(level, mover, box.inflate(EPSILON), target -> !(target instanceof PhysicsPropEntity)
				&& EntitySelector.NO_SPECTATORS.test(target) && mover.canCollideWith(target));
		if (targets.isEmpty()) {
			return List.of();
		}

		var shapes = new ArrayList<VoxelShape>(targets.size());
		for (Entity target : targets) {
			shapes.add(Shapes.create(target.getBoundingBox()));
		}
		return shapes;
	}

	public static boolean enabled(Entity mover) {
		return mover instanceof PhysicsPropEntity || BasinContacts.hasProps(mover.level());
	}

	public static List<OrientedBox> find(Entity mover, Vec3 motion, AABB box) {
		OrientedBox moving = at(mover, box);
		AABB swept = moving.bounds().expandTowards(motion).expandTowards(0.0, mover.maxUpStep(), 0.0).inflate(EPSILON);
		if (mover instanceof Player) {
			swept = swept.expandTowards(0, -FOOT_TOLERANCE, 0);
		}
		List<OrientedBox> contacts = new ArrayList<>();
		if (mover instanceof PhysicsPropEntity) {
			for (Entity target : PhysicsWorld.entities(mover.level(), mover, swept,
					target -> !(target instanceof PhysicsPropEntity) && canCollide(mover, target))) {
				contacts.add(OrientedBox.fromAabb(target.getBoundingBox()));
			}
		}
		for (PhysicsPropEntity target : BasinContacts.nearby(mover.level(), swept)) {
			if (canCollide(mover, target)) {
				contacts.addAll(EntityContactBoxes.at(target).parts());
			}
		}
		return contacts;
	}

	public static boolean isPlayerBoxClear(ServerLevel level, Entity mover, AABB box) {
		if (!PhysicsWorld.noBlockCollision(level, mover, box)
				|| !ordinaryShapes(level, mover, box).isEmpty()) {
			return false;
		}

		OrientedBox playerBox = OrientedBox.fromAabb(box);
		for (var target : BasinContacts.nearby(level, box)) {
			if (canCollide(mover, target)
					&& playerBox.intersects(EntityContactBoxes.at(target))) {
				return false;
			}
		}
		WorldBorder border = level.getWorldBorder();
		return !border.isInsideCloseToBorder(mover, box)
				|| !Shapes.joinIsNotEmpty(border.getCollisionShape(), Shapes.create(box), BooleanOp.AND);
	}

	public static boolean hasNewPropCollision(Entity mover, AABB newBox, AABB oldBox) {
		AABB inset = newBox.deflate(PACKET_INSET);
		OrientedBox current = OrientedBox.fromAabb(inset);
		OrientedBox previous = OrientedBox.fromAabb(oldBox.deflate(PACKET_INSET));
		for (PhysicsPropEntity target : BasinContacts.nearby(mover.level(), inset)) {
			if (canCollide(mover, target)) {
				OrientedBox contact = EntityContactBoxes.at(target);
				if (current.intersects(contact) && !previous.intersects(contact) && !footContact(current, contact)) {
					return true;
				}
			}
		}
		return false;
	}

	public static Vec3 clipHollowPropMotion(PhysicsPropEntity mover, Vec3 travel) {
		OrientedBox moving = EntityContactBoxes.at(mover);
		AABB swept = moving.bounds().expandTowards(travel).inflate(EPSILON);
		double vertical = travel.y;
		double horizontal = 1.0;
		List<OrientedBox> targets = new ArrayList<>();
		if (moving.isHollow()) {
			for (Entity target : PhysicsWorld.entities(mover.level(), mover, swept,
					candidate -> !(candidate instanceof PhysicsPropEntity) && canCollide(mover, candidate))) {
				targets.add(OrientedBox.fromAabb(target.getBoundingBox()));
			}
		}
		for (PhysicsPropEntity target : BasinContacts.nearby(mover.level(), swept)) {
			if (target == mover
					|| !(moving.isHollow()
					|| target instanceof FlyingBasinEntity)
					|| target.hasTopSupport(mover)
					|| (!mover.hasTopSupport(target)
					&& !canCollide(mover, target))) {
				continue;
			}
			targets.addAll(EntityContactBoxes.at(target).parts());
		}
		if (targets.isEmpty()) {
			return travel;
		}
		if (vertical > 0.0) {
			Vec3 up = new Vec3(0.0, vertical, 0.0);
			for (OrientedBox part : moving.parts()) {
				for (OrientedBox target : targets) {
					vertical = Math.min(vertical, travel.y * enteringFraction(part, target, up));
				}
			}
		}
		Vec3 across = new Vec3(travel.x, 0.0, travel.z);
		if (across.lengthSqr() > 0.0) {
			for (OrientedBox part : moving.move(new Vec3(0.0, vertical, 0.0)).parts()) {
				AABB partBounds = part.bounds();
				for (OrientedBox target : targets) {
					AABB targetBounds = target.bounds();
					if (partBounds.minY < targetBounds.maxY - EPSILON && partBounds.maxY > targetBounds.minY + EPSILON) {
						horizontal = Math.min(horizontal, enteringFraction(part, target, across));
					}
				}
			}
		}
		return new Vec3(travel.x * horizontal, vertical, travel.z * horizontal);
	}

	private static double enteringFraction(OrientedBox moving, OrientedBox target, Vec3 travel) {
		double hit = moving.sweep(target, travel);
		if (hit > 0.0) {
			return Math.min(hit, 1.0);
		}
		Vec3 separation = moving.minimumTranslationVector(target);
		if (separation == null) {
			separation = moving.move(travel.normalize().scale(1.0E-5)).minimumTranslationVector(target);
		}
		return separation != null && separation.dot(travel) < 0.0 ? 0.0 : 1.0;
	}

	public static float[] stepHeights(
			Entity mover,
			AABB box,
			float maxStep,
			float deltaY,
			float[] vanilla,
			List<OrientedBox> contacts) {
		OrientedBox moving = at(mover, box);
		double bottom = moving.bounds().minY;
		float[] merged = Arrays.copyOf(vanilla, vanilla.length + contacts.size());
		int count = vanilla.length;
		for (OrientedBox contact : contacts) {
			double topY = actualContactTopY(moving, contact);
			double rise = topY - bottom;
			if (rise >= 0.0 && rise <= maxStep && rise > deltaY) {
				float rounded = (float) rise;
				merged[count++] = rounded < rise ? Math.nextUp(rounded) : rounded;
			}
		}
		Arrays.sort(merged, 0, count);
		int unique = 0;
		for (int index = 0; index < count; index++) {
			if (unique == 0 || merged[index] != merged[unique - 1]) {
				merged[unique++] = merged[index];
			}
		}
		return Arrays.copyOf(merged, unique);
	}

	private static double actualContactTopY(OrientedBox moving, OrientedBox contact) {
		AABB movingBounds = moving.bounds();
		AABB contactBounds = contact.bounds();
		double clampedX = Mth.clamp(moving.center().x, contactBounds.minX, contactBounds.maxX);
		double clampedZ = Mth.clamp(moving.center().z, contactBounds.minZ, contactBounds.maxZ);
		double probeBottom = contactBounds.maxY + 0.05;
		double probeOffsetY = probeBottom - movingBounds.minY;
		OrientedBox probe = translate(moving, new Vec3(
				clampedX - moving.center().x, probeOffsetY, clampedZ - moving.center().z));
		double span = (contactBounds.maxY - contactBounds.minY) + 0.1;
		Vec3 down = new Vec3(0.0, -span, 0.0);
		double hit = probe.sweep(contact, down);
		if (Double.isFinite(hit) && hit >= 0.0 && hit <= 1.0) {
			return probeBottom + down.y * hit;
		}
		return contactBounds.maxY;
	}

	// 沿竖直方向短距离扫掠，检查平台移动后脚下是否失去支撑。
	// 校验移动数据包时，抬高后仍相交的墙面或天花板不能算作脚下的浅层接触。
	private static boolean footContact(OrientedBox player, OrientedBox target) {
		OrientedBox raised = player.move(new Vec3(0, FOOT_TOLERANCE, 0));
		double hit = raised.sweep(target, new Vec3(0, -2 * FOOT_TOLERANCE, 0));
		return hit > 0 && hit <= 1;
	}

	public static AABB movementBounds(Entity mover, Vec3 motion, AABB box) {
		AABB swept = box.expandTowards(motion);
		if (mover instanceof Player && motion.y <= 0 && motion.horizontalDistanceSqr() > 0) {
			swept = swept.expandTowards(0, mover.maxUpStep(), 0);
		}
		return swept;
	}

	public static List<VoxelShape> movementObstacles(Entity mover, Vec3 motion, AABB box,
			Level level, List<VoxelShape> shapes) {
		AABB swept = movementBounds(mover, motion, box);
		List<VoxelShape> obstacles = new ArrayList<>(shapes);
		var border = level.getWorldBorder();
		if (border.isInsideCloseToBorder(mover, swept)) { obstacles.add(border.getCollisionShape()); }
		PhysicsWorld.blocks(level, mover, swept).forEach(obstacles::add);
		return obstacles;
	}

	public static Vec3 clip(Entity mover, Vec3 motion, AABB startBox, List<VoxelShape> shapes, List<OrientedBox> contacts) {
		OrientedBox moving = at(mover, startBox);
		double vertical = clipVertical(motion.y, startBox, shapes, moving, contacts);
		Vec3 rise = new Vec3(0.0, vertical, 0.0);
		AABB box = startBox.move(rise);
		moving = translate(moving, rise);

		double dx = motion.x;
		double dz = motion.z;
		if (dx != 0.0 || dz != 0.0) {
			boolean zFirst = Math.abs(dx) < Math.abs(dz);
			if (zFirst) {
				dz = Shapes.collide(Axis.Z, box, shapes, dz);
				dx = Shapes.collide(Axis.X, box.move(0.0, 0.0, dz), shapes, dx);
			} else {
				dx = Shapes.collide(Axis.X, box, shapes, dx);
				dz = Shapes.collide(Axis.Z, box.move(dx, 0.0, 0.0), shapes, dz);
			}
		}
		return slideAlongContacts(mover, motion, startBox, shapes, contacts, moving, box, vertical, dx, dz);
	}

	private static Vec3 slideAlongContacts(Entity mover, Vec3 motion, AABB startBox, List<VoxelShape> shapes, List<OrientedBox> contacts, OrientedBox moving, AABB box, double vertical, double dx, double dz) {
		double clippedX = dx;
		double clippedZ = dz;
		double liftY = 0.0;
		boolean player = mover instanceof Player;
		boolean canStep = canStep(mover, motion, vertical, box, dx, dz, contacts);
		double maxStep = canStep ? mover.maxUpStep() : 0.0;
		List<OrientedBox> overhead = player ? contacts : List.of();
		for (int iter = 0; iter < MAX_SLIDE_ITERATIONS; iter++) {
			boolean adjusted = false;
			OrientedBox trial = translate(moving, new Vec3(dx, liftY, dz));
			for (OrientedBox target : contacts) {
				Vec3 mtv = trial.minimumTranslationVector(target);
				if (mtv == null) {
					continue;
				}
				double mtvLen = mtv.length();
				if (mtvLen <= EPSILON) {
					continue;
				}
				double rise = contactRise(trial, target, mtv, mtvLen, player, canStep, maxStep, liftY, dx, dz);
				if (rise > 0 && clipVertical(rise, box.move(dx, liftY, dz), shapes, trial, overhead) >= rise - EPSILON) {
					liftY += rise;
					trial = translate(moving, new Vec3(dx, liftY, dz));
					adjusted = true;
					continue;
				}
				// 大步跨过边沿后，最短的脱离方向可能是竖直向上。
				// 若头顶空间不足以迈上去，就在穿过的面上截断位移，并保留沿边移动的分量。
				if (player && mtv.y > 0 && mtv.horizontalDistanceSqr() < EPSILON * EPSILON) {
					Vec3 across = new Vec3(dx, 0, dz);
					var hit = moving.move(new Vec3(0, liftY, 0)).firstImpact(target, across);
					if (hit == null) {
						continue;
					}
					Vec3 normal = hit.normal().multiply(1, 0, 1).normalize();
					mtv = normal.scale(-across.dot(normal) * (1 - hit.time()) + EPSILON);
				}
				if (mtv.x != 0.0 || mtv.z != 0.0) {
					Vec3 adjustedMotion = clipSlide(box, shapes, dx, liftY, dz, mtv, player);
					if (adjustedMotion == null) {
						continue;
					}
					dx = adjustedMotion.x;
					dz = adjustedMotion.z;
					trial = translate(moving, new Vec3(dx, liftY, dz));
					adjusted = true;
				}
			}
			if (!adjusted) {
				break;
			}
		}
		Vec3 result = new Vec3(dx, vertical + liftY, dz);
		if (liftY == 0.0 && dx == clippedX && dz == clippedZ) {
			return result;
		}
		AABB swept = startBox.expandTowards(result);
		return Entity.collideBoundingBox(mover, result, startBox, mover.level(), ordinaryShapes(mover.level(), mover, swept));
	}

	private static boolean canStep(Entity mover, Vec3 motion, double vertical, AABB box, double dx, double dz,
			List<OrientedBox> contacts) {
		boolean canStep = !(mover instanceof Player) || (motion.y <= EPSILON && (mover.onGround() || vertical > motion.y + EPSILON));
		if (!canStep && motion.y <= EPSILON && (dx != 0 || dz != 0)) {
			OrientedBox feet = OrientedBox.fromAabb(box.deflate(PACKET_INSET, 0, PACKET_INSET));
			canStep = contacts.stream().anyMatch(target -> footContact(feet, target));
		}
		return canStep;
	}

	private static @Nullable Vec3 clipSlide(AABB box, List<VoxelShape> shapes, double dx, double liftY,
			double dz, Vec3 mtv, boolean player) {
		double correction = 1.0;
		if (player) {
			double inward = -(dx * mtv.x + dz * mtv.z);
			if (inward <= EPSILON * EPSILON) {
				return null;
			}
			correction = Math.min(1.0, inward / mtv.horizontalDistanceSqr());
		}
		dx += mtv.x * correction;
		dz += mtv.z * correction;
		AABB liftedBox = box.move(0.0, liftY, 0.0);
		boolean zFirst = Math.abs(dx) < Math.abs(dz);
		if (zFirst) {
			dz = Shapes.collide(Axis.Z, liftedBox, shapes, dz);
			dx = Shapes.collide(Axis.X, liftedBox.move(0.0, 0.0, dz), shapes, dx);
		} else {
			dx = Shapes.collide(Axis.X, liftedBox, shapes, dx);
			dz = Shapes.collide(Axis.Z, liftedBox.move(dx, 0.0, 0.0), shapes, dz);
		}
		return new Vec3(dx, liftY, dz);
	}

	private static double contactRise(OrientedBox trial, OrientedBox target, Vec3 mtv, double length,
			boolean player, boolean canStep, double maxStep, double lift, double dx, double dz) {
		if (mtv.y > UPWARD_SLOPE_RATIO * length && (!player || canStep && dx * dx + dz * dz > EPSILON * EPSILON)) {
			double rise = length * length / mtv.y;
			return !player || lift + rise <= maxStep + EPSILON ? rise : 0;
		}
		if (mtv.y < -UPWARD_SLOPE_RATIO * length || maxStep <= 0 || dx == 0 && dz == 0) {
			return 0;
		}

		double rise = actualContactTopY(trial, target) - trial.bounds().minY;
		if (rise <= 0 || lift + rise > maxStep + EPSILON) {
			return 0;
		}
		return translate(trial, new Vec3(0, rise + EPSILON, 0)).intersects(target) ? 0 : rise;
	}

	private static double clipVertical(
			double delta,
			AABB box,
			List<VoxelShape> shapes,
			OrientedBox moving,
			List<OrientedBox> contacts) {
		double clipped = delta == 0.0 ? 0.0 : Shapes.collide(Axis.Y, box, shapes, delta);
		if (clipped == 0.0) {
			return 0.0;
		}
		Vec3 travel = new Vec3(0.0, clipped, 0.0);
		double fraction = 1.0;
		AABB movingBounds = moving.bounds();
		for (OrientedBox target : contacts) {
			double hit = moving.sweep(target, travel);
			if (hit >= fraction) {
				continue;
			}
			AABB targetBounds = target.bounds();
			if (clipped < 0.0 && (hit > 0.0 || movingBounds.minY >= targetBounds.maxY - 0.18)) {
				fraction = Math.min(fraction, hit);
				continue;
			}
			if (clipped > 0.0 && (hit > 0.0 || movingBounds.maxY <= targetBounds.minY + 0.18)) {
				fraction = Math.min(fraction, hit);
				continue;
			}
			if (hit == 0.0) {
				Vec3 mtv = moving.minimumTranslationVector(target);
				if (mtv != null && mtv.y * clipped < -EPSILON) {
					fraction = 0.0;
				}
			}
		}
		return clipped * fraction;
	}

	private static OrientedBox at(Entity mover, AABB box) {
		return mover instanceof PhysicsPropEntity
				? translate(EntityContactBoxes.at(mover), box.getCenter().subtract(mover.getBoundingBox().getCenter()))
				: OrientedBox.fromAabb(box);
	}

	private static OrientedBox translate(OrientedBox box, Vec3 offset) {
		return box.move(offset);
	}

	public static boolean yieldsToOrdinaryEntities(PhysicsPropEntity prop) {
		return prop instanceof ThrownFirecracker || prop instanceof FirecrackerChainEntity || prop instanceof FireworkCarrierEntity;
	}

	public static boolean canWakeSleepingProp(Entity mover, PhysicsPropEntity target) {
		return !target.isGluedTo(mover)
				&& (!(mover instanceof PhysicsPropEntity prop) || !prop.isGluedTo(target))
				&& canCollide(mover, target, true);
	}

	public static boolean canCollide(Entity mover, Entity target) {
		return canCollide(mover, target, false);
	}

	private static boolean canCollide(Entity mover, Entity target, boolean sleepingContact) {
		if (mover instanceof ThrownFirecracker launched && launched.ignoresLaunchContact(target)
				|| target instanceof ThrownFirecracker incoming && incoming.ignoresLaunchContact(mover)) {
			return false;
		}
		if ((mover instanceof PhysicsPropEntity prop && prop.hasTopSupport(target))
				|| (target instanceof PhysicsPropEntity supported && supported.hasTopSupport(mover))) {
			return false;
		}
		if (mover instanceof PrimedTnt tnt && target instanceof FlyingBasinEntity basin && basin.isSupportedByTnt(tnt)) {
			return false;
		}
		if (mover instanceof FlyingBasinEntity basin && target instanceof PrimedTnt tnt && basin.isSupportedByTnt(tnt)) {
			return false;
		}
		if (target instanceof PhysicsPropEntity prop) {
			if (!(mover instanceof PhysicsPropEntity) && (prop.isGluedTo(mover)
					|| !sleepingContact && (yieldsToOrdinaryEntities(prop)
					|| mover instanceof Player && !(prop instanceof FlyingBasinEntity)))) {
				return false;
			}
			return mover != target && EntitySelector.NO_SPECTATORS.test(target)
					&& prop.participatesInObbContact() && !mover.isPassengerOfSameVehicle(prop);
		}
		return mover != target && EntitySelector.NO_SPECTATORS.test(target) && mover.canCollideWith(target);
	}
}
