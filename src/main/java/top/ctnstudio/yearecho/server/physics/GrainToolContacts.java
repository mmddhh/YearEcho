package top.ctnstudio.yearecho.server.physics;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import top.ctnstudio.yearecho.common.entity.physics.BodyMass;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainTool;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepPath;
import top.ctnstudio.yearecho.events.EntityMotionEvents;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.collision.ContactManifold;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.OrientedBox;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * 服务端计算扫动和簸箕外壳的运动，只同步受影响刚体的运动结果。
 */
public final class GrainToolContacts {
	private static final Map<Player, GrainToolContacts> ACTIVE = new WeakHashMap<>();
	private final Map<InteractionHand, Pan> pans = new EnumMap<>(InteractionHand.class);
	private final ResourceKey<Level> dimension;
	private long lastTick = Long.MIN_VALUE;
	private int strokeAge;
	private @Nullable SweepPath stroke;

	private GrainToolContacts(Player player) {
		dimension = player.level().dimension();
	}

	public static void start(Player player, SweepPath path) {
		var state = ACTIVE.computeIfAbsent(player, GrainToolContacts::new);
		state.stroke = path;
		state.strokeAge = 0;
	}

	public static void tick(ServerLevel level, Player player) {
		boolean pan = player.getMainHandItem().is(YearEchoItems.DUSTPAN.get()) || player.getOffhandItem().is(YearEchoItems.DUSTPAN.get());
		if (!pan && !ACTIVE.containsKey(player)) {
			return;
		}
		var state = ACTIVE.computeIfAbsent(player, GrainToolContacts::new);
		if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || state.dimension != level.dimension()
				|| EntityMotionEvents.isDiscontinuous(level, player)) {
			ACTIVE.remove(player);
			return;
		}
		long now = level.getGameTime();
		if (state.lastTick == now) {
			return;
		}
		if (state.lastTick != now - 1) {
			state.pans.clear();
		}
		state.lastTick = now;
		if (state.stroke != null && (state.strokeAge >= GrainTool.STROKE_TICKS || !state.stroke.valid(player, 1))) {
			state.stroke = null;
		}
		if (!pan && state.stroke == null) {
			ACTIVE.remove(player);
			return;
		}
		List<Surface> surfaces = new ArrayList<>();
		if (state.stroke != null) {
			brush(level, state.stroke, state.strokeAge++, surfaces);
		}
		for (InteractionHand hand : InteractionHand.values()) {
			Pan old = state.pans.remove(hand);
			if (!player.getItemInHand(hand).is(YearEchoItems.DUSTPAN.get())) {
				continue;
			}
			Pan current = state.pan(player, hand, old);
			if (current == null) {
				continue;
			}
			state.pans.put(hand, current);
			if (old != null) {
				current.sweep(old, surfaces);
			}
		}
		if (surfaces.isEmpty()) {
			return;
		}
		AABB bounds = surfaces.getFirst().box.bounds();
		for (Surface part : surfaces) {
			bounds = bounds.minmax(part.box.bounds());
		}
		for (Entity body : level.getEntities(player, bounds.inflate(EntityContactBoxes.BROAD_PHASE_MARGIN),
				entity -> entity instanceof PhysicsPropEntity || entity instanceof PhysicsItemEntity)) {
			if (!body.isAlive() || body.isPassenger() || body.noPhysics) {
				continue;
			}
			if (body instanceof PhysicsPropEntity prop && (prop.isRigidlyAttached() || !prop.participatesInObbContact())) {
				continue;
			}
			push(level, player, body, surfaces);
		}
	}

	private static void brush(ServerLevel level, SweepPath path, int age, List<Surface> surfaces) {
		double duration = GrainTool.STROKE_TICKS * .8;
		if (age >= duration) {
			return;
		}
		double from = age / duration;
		double to = Math.min(1, (age + 1) / duration);
		int samples = Math.max(1, (int) Math.ceil(path.point(from).distanceTo(path.point(to)) / .1));
		for (int index = 0; index <= samples; index++) {
			double t = from + (to - from) * index / samples;
			path.brush(level, t, path.brushRotation(t), (center, half, rotation, force) ->
					surfaces.add(new Surface(box(center, half, rotation), point -> force)));
		}
	}

	private static OrientedBox box(Vec3 center, Vec3 half, Quaternionf rotation) {
		// 浮点球面插值可能使四元数长度偏离 1，导致有向包围盒的单位轴检查失败。
		var basis = new Quaterniond(rotation).normalize();
		var axis = new Vector3d();
		return new OrientedBox(center, half, vector(basis.transformPositiveX(axis)),
				vector(basis.transformPositiveY(axis)), vector(basis.transformPositiveZ(axis)));
	}

	private static Vec3 vector(Vector3d axis) {
		return new Vec3(axis.x, axis.y, axis.z);
	}

	private static void push(ServerLevel level, Player player, Entity body, List<Surface> surfaces) {
		OrientedBox shape = EntityContactBoxes.at(body);
		BodyMass mass = body instanceof PhysicsPropEntity prop ? new BodyMass(shape, prop.physicsMaterial()) : new BodyMass(shape);
		Vec3 impulse = Vec3.ZERO;
		Vec3 contact = Vec3.ZERO;
		for (Surface surface : surfaces) {
			if (!surface.box.bounds().intersects(shape.bounds())) {
				continue;
			}
			for (OrientedBox part : shape.parts()) {
				Vec3 overlap = part.minimumTranslationVector(surface.box);
				if (overlap == null) {
					continue;
				}
				Vec3 normal = overlap.normalize();
				var patch = ContactManifold.points(part, surface.box, normal);
				Vec3 point = Vec3.ZERO;
				for (Vec3 p : patch) {
					point = point.add(p);
				}
				point = point.scale(1. / patch.size());
				Vec3 drive = surface.velocityAt.apply(point);
				double speed = Math.min(.24, drive.length());
				if (speed < .001 || drive.dot(normal) <= 0) {
					continue;
				}
				Vec3 arm = point.subtract(mass.center);
				Vec3 motion = body instanceof PhysicsPropEntity prop ? prop.velocityAt(point) : ((PhysicsItemEntity) body).velocityAtOffset(arm);
				Vec3 direction = drive.normalize();
				double closing = Math.min(speed, speed - motion.dot(direction));
				if (closing <= .001) {
					continue;
				}
				Vec3 torque = arm.cross(direction);
				double response = mass.inverseMass + torque.dot(mass.angularResponse(shape, torque));
				// 手部质量有限，接触点也会产生转动，两者共同限制重物或擦边命中时的加速度。
				double strength = closing * direction.dot(normal) / (response + 1.5);
				if (strength * strength <= impulse.lengthSqr()) {
					continue;
				}
				if (level.clip(new ClipContext(player.getEyePosition(), point, ClipContext.Block.COLLIDER,
						ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) {
					continue;
				}
				contact = point;
				impulse = direction.scale(strength);
			}
		}
		// 同一玩家在一刻内用相邻刷毛、容器角点或中间姿态击中同一刚体时，只算一次。
		if (impulse.lengthSqr() <= 1e-8) {
			return;
		}
		if (body instanceof PhysicsPropEntity prop) {
			prop.applyImpulseAt(contact, impulse);
		} else {
			((PhysicsItemEntity) body).applyContactImpulse(shape, mass, contact.subtract(mass.center), impulse);
		}
	}

	private @Nullable Pan pan(Player player, InteractionHand hand, @Nullable Pan old) {
		var stack = player.getItemInHand(hand);
		int id = GrainTool.vesselId(stack);
		Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
		if (hand == InteractionHand.OFF_HAND && player.isShiftKeyDown() && player.getMainHandItem().is(YearEchoItems.BROOM.get())) {
			SweepPath path = stroke;
			if (path == null) {
				var hit = player.pick(player.blockInteractionRange(), 1, false);
				if (hit.getType() != HitResult.Type.BLOCK) {
					return null;
				}
				path = new SweepPath(SweepPath.target(player, hit.getLocation(), 1), forward,
						GrainTool.radius(player.getMainHandItem()), true, player.getMainArm() == HumanoidArm.LEFT);
			}
			Vec3 floor = SweepPath.floor(player.level(), path.pan());
			if (floor == null) {
				return null;
			}
			Vec3 mouth = path.side();
			return new Pan(id, true, 0, floor.add(0, 2.1 / 16, 0), new Quaternionf().rotationTo(0, 0, -1, (float) mouth.x, 0, (float) mouth.z));
		}
		// 无法取得动画手部骨骼时，使用与 ToolScene 相同的相机相对姿态。
		boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
		boolean loaded = GrainSnapshot.hasLoad(stack);
		boolean pouring = player.isUsingItem() && player.getUsedItemHand() == hand;
		float tilt = Math.clamp((old == null ? 0 : old.tilt) + (pouring ? .14f : -.19f), 0, 2.42f);
		Vec3 side = new Vec3(-forward.z, 0, forward.x);
		Vec3 center = player.getEyePosition().add(forward.scale(loaded ? .88 : .67))
				.add(side.scale(right ? .32 : -.32)).add(0, loaded || pouring ? -.52 : -.69, 0);
		return new Pan(id, false, tilt, center, new Quaternionf().rotateY((float) Math.toRadians(180 - player.getYRot())).rotateX(-tilt));
	}

	private record Pan(int id, boolean low, float tilt, Vec3 center, Quaternionf rotation) {
		Vec3 world(Vec3 local) {
			return center.add(new Vec3(rotation.transform(local.toVector3f())));
		}

		void sweep(Pan old, List<Surface> surfaces) {
			double travel = old.center.distanceTo(center);
			double angle = 2 * Math.acos(Math.min(1, Math.abs(old.rotation.dot(rotation))));
			if (old.id != id || old.low != low || travel > .65 || angle > Math.PI / 3 || travel + angle < .001) {
				return;
			}
			int samples = (int) Math.ceil((travel + angle * .6) / .055);
			for (int i = 1; i <= samples; i++) {
				float t = (float) i / samples;
				Quaternionf basis = old.rotation.slerp(rotation, t, new Quaternionf());
				Vec3 pivot = old.center.lerp(center, t);
				for (var wall : SweepPath.PAN_WALLS) {
					Vec3 local = new Vec3(wall.x(), wall.y(), wall.z()).scale(1. / 16);
					Vec3 at = pivot.add(new Vec3(basis.transform(local.toVector3f())));
					Vec3 half = new Vec3(wall.width(), wall.height(), wall.depth()).scale(1. / 16);
					surfaces.add(new Surface(box(at, half, basis), point -> {
						Vec3 offset = new Vec3(basis.transformInverse(point.subtract(pivot).toVector3f()));
						return world(offset).subtract(old.world(offset));
					}));
				}
			}
		}
	}

	private record Surface(OrientedBox box, Function<Vec3, Vec3> velocityAt) {
	}
}
