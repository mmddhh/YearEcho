package top.ctnstudio.yearecho.server.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import top.ctnstudio.yearecho.api.physics.PhysicsEntities;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.mixin.entity.ServerPlayerTeleportSequenceAccessor;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedContacts;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.physics.ISegmentedBody;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.world.entity.physics.SegmentContacts;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;

@SuppressWarnings("SuspiciousMethodCalls")
public class EntityMotion {
	private static final int MAX_SECTIONS = 64;
	private static final double CONTACT_EPSILON = 1.0E-7;
	private static final double SIDE_NORMAL_RATIO = 0.5;
	private static final Map<ServerLevel, Frame> FRAMES = new IdentityHashMap<>();
	private static final Map<ServerLevel, Set<Entity>> SEGMENTS = new IdentityHashMap<>();

	private static final Map<ServerLevel, BigRedContacts> RED_CONTACTS = new IdentityHashMap<>();

	private static final Map<ServerPlayer, PlayerStep> PLAYER_STEPS = new IdentityHashMap<>();
	private static final Map<ServerLevel, WakeState> WAKE_STATES = new IdentityHashMap<>();

	public static void activate(ServerLevel server) {
		if (frame(server) == null) {
			FRAMES.put(server, new Frame(PhysicsWorld.tick(server)));
		}
		FRAMES.get(server).allEntities = true;
	}

	public static List<Entity> movingThrough(ServerLevel server, AABB bounds) {
		Frame frame = frame(server);
		if (frame == null) {
			return List.of();
		}
		SectionRange sections = new SectionRange(bounds);
		var candidates = new LinkedHashSet<Entity>();
		if (sections.isBounded()) {
			sections.forEach(key -> {
				List<Entity> occupants = frame.sections.get(key);
				if (occupants != null) {
					candidates.addAll(occupants);
				}
			});
			candidates.addAll(frame.largeMotions);
		} else {
			candidates.addAll(frame.motions.keySet());
		}
		candidates.removeIf(entity -> {
			Motion motion = frame.motions.get(entity);
			return motion == null || entity.isRemoved() || entity.level() != server || !motion.bounds.intersects(bounds);
		});
		return List.copyOf(candidates);
	}

	public static List<BigRedFirecracker> bigRedsNear(ServerLevel server, AABB area) {
		var result = new ArrayList<BigRedFirecracker>();
		for (Entity entity : SEGMENTS.getOrDefault(server, Set.of())) {
			if (entity instanceof BigRedFirecracker red && red.isAlive() && red.getBoundingBox().intersects(area)) {
				result.add(red);
			}
		}
		return result;
	}

	public static @Nullable OrientedBox startBox(ServerLevel server, Entity entity, OrientedBox current) {
		Frame frame = frame(server);
		Motion motion = frame == null ? null : frame.motions.get(entity);
		return motion != null && motion.start.isContinuous(entity) && motion.start.matchesShape(entity)
				&& samePose(motion.end, current)
				&& motion.startBox.halfExtents().distanceToSqr(current.halfExtents()) <= 1.0E-14
				? motion.startBox : null;
	}

	public static boolean isDiscontinuous(ServerLevel server, Entity entity) {
		Frame frame = frame(server);
		Sample sample = frame == null ? null : frame.starts.get(entity);
		return entity.level() != server || (sample != null && !sample.isContinuous(entity));
	}

	private static void expireFrame(ServerLevel server) {
		if (frame(server) == null) {
			FRAMES.remove(server);
		}
	}

	public static void levelUnloaded(ServerLevel server) {
		FRAMES.remove(server);
		WAKE_STATES.remove(server);
		SEGMENTS.remove(server);
		RED_CONTACTS.remove(server);
		server.players().forEach(PLAYER_STEPS::remove);
	}

	public static <T extends Entity & IPhysicsBody> void trackSleeping(T prop) {
		if (prop.level() instanceof ServerLevel server && !prop.isRemoved()) {
			WakeState state = WAKE_STATES.computeIfAbsent(server, ignored -> new WakeState());
			state.removeSleeper(prop);
			OrientedBox box = EntityContactBoxes.at(prop);
			SectionRange sections = new SectionRange(box.bounds().inflate(CONTACT_EPSILON));
			state.sleepers.put(prop, box);
			if (sections.isBounded()) {
				sections.forEach(key -> state.sections.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(prop));
			} else {
				state.large.add(prop);
			}
		}
	}

	public static <T extends Entity & IPhysicsBody> void untrackSleeping(T prop) {
		if (prop.level() instanceof ServerLevel server) {
			WakeState state = WAKE_STATES.get(server);
			if (state != null && state.sleepers.containsKey(prop)) {
				state.removeSleeper(prop);
				if (!prop.isRemoved() && PhysicsEntities.added(prop)) {
					state.samples.computeIfAbsent(prop, ignored -> new Sample()).capture(prop);
				}
			}
		}
	}

	public static void queueFreeWake(PhysicsPropEntity prop) {
		if (prop.level() instanceof ServerLevel server && !prop.isRemoved()) {
			WAKE_STATES.computeIfAbsent(server, ignored -> new WakeState()).freeWakes.add(prop);
		}
	}

	public static void joined(ServerLevel server, Entity entity) {
		if (entity instanceof PhysicsPropEntity prop) {
			PropTicks.joined(server, prop);
		}
		if (entity instanceof ISegmentedBody) {
			SEGMENTS.computeIfAbsent(server, ignored -> new LinkedHashSet<>()).add(entity);
		}
		queueLanding(server, entity);
	}

	public static void left(ServerLevel server, Entity entity) {
		if (entity instanceof ServerPlayer player) {
			PLAYER_STEPS.remove(player);
			BasinProgress.left(player);
		}
		PropTicks.left(server, entity);
		if (entity instanceof ISegmentedBody) {
			var segments = SEGMENTS.get(server);
			if (segments != null && segments.remove(entity) && segments.isEmpty()) {
				SEGMENTS.remove(server);
			}
		}
		WakeState state = WAKE_STATES.get(server);
		if (state == null) {
			return;
		}

		state.samples.remove(entity);
		state.landings.remove(entity);
		state.passengers.remove(entity);
		state.removeSleeper(entity);
		if (entity instanceof PhysicsPropEntity prop) {
			state.freeWakes.remove(prop);
		}
	}

	public static void queueLanding(ServerLevel server, Entity entity) {
		WakeState state = WAKE_STATES.get(server);
		if (state != null && !state.sleepers.isEmpty()) {
			state.landings.add(entity);
		}
	}

	public static void beforeLevelTick(ServerLevel server) {
		expireFrame(server);
		finishWakeSamples(server);
		BasinContacts.beforeLevelTick(server);
		if (SEGMENTS.containsKey(server)) {
			int tick = PhysicsWorld.tick(server);
			if (frame(server) == null) {
				FRAMES.put(server, new Frame(tick));
			}
			for (ServerPlayer player : server.players()) {
				PLAYER_STEPS.computeIfAbsent(player, ignored -> new PlayerStep()).sample(player, tick);
			}
		}
	}

	public static void afterLevelTick(ServerLevel server) {
		for (ServerPlayer player : server.players()) {
			GrainToolContacts.tick(server, player);
		}
		finishWakeSamples(server);
		PropTicks.afterLevelTick(server);
		finishMotion(server);
	}

	private static void finishMotion(ServerLevel server) {
		finishPassengerMotions(server);
		// 刚体岛已写回，分节体按实际扫过的形状结算一次接触。
		Frame frame = frame(server);
		if (frame != null) {
			for (Entity entity : frame.segmented) {
				if (entity.isAlive() && entity instanceof ISegmentedBody body) {
					SegmentContacts.resolve(server, body, entity.getBoundingBox());
				}
			}
		}
		var segments = SEGMENTS.get(server);
		if (segments != null) {
			RED_CONTACTS.computeIfAbsent(server, ignored -> new BigRedContacts()).resolve(server, segments);
		}
		finishFreeMotion(server);
		BasinContacts.finishPending(server);
	}

	private static void finishFreeMotion(ServerLevel server) {
		finishWakeSamples(server);
		resumeFreeWakes(server);
	}

	public static void afterServerTick(MinecraftServer minecraftServer) {
		for (ServerLevel server : minecraftServer.getAllLevels()) {
			finishFreeMotion(server);
			BasinContacts.finishPending(server);
		}
	}

	private static void resumeFreeWakes(ServerLevel server) {
		WakeState state = WAKE_STATES.get(server);
		if (state == null) {
			return;
		}
		while (!state.freeWakes.isEmpty()) {
			List<PhysicsPropEntity> pending = List.copyOf(state.freeWakes);
			state.freeWakes.clear();
			for (PhysicsPropEntity prop : pending) {
				if (prop.isRemoved() || prop.level() != server) {
					continue;
				}

				if (!state.sleepers.isEmpty()) {
					state.samples.put(prop, new Sample().capture(prop));
				}
				prop.resumeFreePhysicsAfterWake();
				sampleWakeMotion(server, state, prop, true);
			}
		}
		if (state.sleepers.isEmpty()) {
			WAKE_STATES.remove(server);
		}
	}

	private static void finishWakeSamples(ServerLevel server) {
		WakeState state = WAKE_STATES.get(server);
		if (state == null) {
			return;
		}

		drainWakeSamples(server, state, state.landings, false);
		drainWakeSamples(server, state, state.passengers, true);
	}

	private static void drainWakeSamples(ServerLevel server, WakeState state, Set<Entity> queued, boolean allowSweep) {
		if (queued.isEmpty()) {
			return;
		}

		var pending = new ArrayList<>(queued);
		queued.clear();
		for (Entity entity : pending) {
			sampleWakeMotion(server, state, entity, allowSweep);
		}
	}

	private static void sampleWakeMotion(ServerLevel server, WakeState state, Entity entity, boolean allowSweep) {
		if (state.sleepers.isEmpty() || entity instanceof ISegmentedBody) {
			return;
		}

		if (!activeIn(server, entity) || entity.isSpectator() || state.sleepers.containsKey(entity)) {
			return;
		}

		Sample current = state.scratch.capture(entity);
		Sample previous = state.samples.put(entity, current);
		state.scratch = previous == null ? new Sample() : previous;
		boolean queuedLanding = state.landings.remove(entity);
		if (previous == null ? allowSweep && !queuedLanding : previous.sameShapeAndPose(current)) {
			return;
		}

		boolean sweep = !queuedLanding
				&& allowSweep
				&& previous.matchesShape(entity)
				&& previous.isContinuous(entity, current);
		wakeNeighbors(server, state, entity, current, sweep ? previous : null);
	}

	private static void wakeNeighbors(ServerLevel server, WakeState state, Entity entity, Sample current,
			@Nullable Sample previous) {
		AABB bounds = previous != null ? current.sweptBounds(previous) : current.bounds;
		bounds = bounds.inflate(CONTACT_EPSILON);
		SectionRange range = new SectionRange(bounds);
		var candidates = state.candidates(range);
		if (candidates.isEmpty()) {
			return;
		}

		OrientedBox end = null;
		OrientedBox start = null;
		for (Entity sleeper : candidates) {
			OrientedBox target = state.sleepers.get(sleeper);
			if (!canWake(server, entity, sleeper, target, bounds)) {
				continue;
			}

			if (end == null) {
				end = EntityContactBoxes.at(entity);
				start = previous != null ? previous.restoreBox(entity, current, end) : null;
			}
			if (!wakeContact(start, end, target, sideContactOnly(entity, sleeper))) {
				continue;
			}

			if (sleeper instanceof PhysicsPropEntity prop) {
				prop.wakePhysics();
				continue;
			}
			if (sleeper instanceof ISegmentedBody body) {
				body.wakePhysics();
			}
		}
	}

	private static boolean activeIn(ServerLevel server, Entity entity) {
		return entity.isAlive() && entity.level() == server && PhysicsEntities.added(entity);
	}

	private static boolean canWake(ServerLevel server, Entity entity, Entity sleeper, @Nullable OrientedBox target, AABB bounds) {
		if (target == null || !bounds.intersects(target.bounds()) || !activeIn(server, sleeper)) {
			return false;
		}

		if (sleeper instanceof PhysicsPropEntity prop && !EntityMovementContacts.canWakeSleepingProp(entity, prop)) {
			return false;
		}

		return !(sleeper instanceof ISegmentedBody) || entity instanceof LivingEntity || entity instanceof IPhysicsBody;
	}

	private static boolean sideContactOnly(Entity mover, Entity sleeper) {
		if (!(sleeper instanceof PhysicsPropEntity prop) || mover instanceof PhysicsPropEntity) {
			return false;
		}

		return EntityMovementContacts.yieldsToOrdinaryEntities(prop) && !EntityMovementContacts.canCollide(prop, mover);
	}

	private static boolean wakeContact(
			@Nullable OrientedBox start,
			OrientedBox end,
			OrientedBox target,
			boolean sideOnly) {
		if (sideOnly ? hasSideContact(end, target) : Double.isFinite(end.sweep(target, Vec3.ZERO))) {
			return true;
		}
		if (start == null) {
			return false;
		}

		var from = start.parts();
		var to = end.parts();
		if (from.size() != to.size()) {
			return false;
		}

		var obstacles = target.parts();
		for (int index = 0; index < from.size(); index++) {
			OrientedBox first = from.get(index);
			OrientedBox last = to.get(index);
			if (first.halfExtents().distanceToSqr(last.halfExtents()) > 1.0E-14) {
				continue;
			}
			for (OrientedBox part : obstacles) {
				double hit = first.sweep(last, part, part);
				if (Double.isFinite(hit) && (!sideOnly
						|| hasSideContact(first.move(last.center().subtract(first.center()).scale(hit)), part))) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean hasSideContact(OrientedBox mover, OrientedBox target) {
		for (OrientedBox part : target.parts()) {
			OrientedBox probe = new OrientedBox(part.center(), part.halfExtents().add(CONTACT_EPSILON,
					CONTACT_EPSILON, CONTACT_EPSILON), part.axisX(), part.axisY(), part.axisZ());
			Vec3 separation = probe.minimumTranslationVector(mover);
			if (separation != null && Math.abs(separation.y) <= SIDE_NORMAL_RATIO * separation.length()) {
				return true;
			}
		}
		return false;
	}

	public static void beforeEntityTick(ServerLevel server, Entity entity) {
		WakeState state = WAKE_STATES.get(server);
		if (state != null && !state.sleepers.isEmpty()) {
			if (state.samples.containsKey(entity) || state.landings.contains(entity)) {
				sampleWakeMotion(server, state, entity, entity instanceof ServerPlayer);
			} else {
				if (!state.sleepers.containsKey(entity)) {
					state.samples.put(entity, new Sample().capture(entity));
				}
			}
			if (entity.isPassenger()) {
				state.passengers.add(entity);
			}
		}
		Frame frame = frame(server);
		if (frame != null && !(entity instanceof ISegmentedBody) && (frame.allEntities || entity instanceof IPhysicsBody)) {
			Sample start = new Sample().capture(entity);
			frame.starts.put(entity, start);
			if (entity.isPassenger()) {
				frame.passengers.putIfAbsent(entity, start);
			}
		}
	}

	public static void afterEntityTick(Entity entity) {
		if (!(entity.level() instanceof ServerLevel server)) {
			return;
		}
		WakeState state = WAKE_STATES.get(server);
		if (state != null && !state.sleepers.isEmpty()) {
			if (entity.isPassenger() || state.passengers.contains(entity)) {
				state.passengers.add(entity);
			} else {
				sampleWakeMotion(server, state, entity, true);
			}
		}
		Frame frame = frame(server);
		if (frame != null && entity instanceof ISegmentedBody) {
			frame.segmented.add(entity);
		}
		Sample start = frame == null ? null : frame.starts.get(entity);
		if (frame == null || start == null) {
			return;
		}
		if (entity.isPassenger() || frame.passengers.containsKey(entity)) {
			frame.passengers.putIfAbsent(entity, start);
			return;
		}
		recordMotion(server, frame, entity, start);
	}

	private static void finishPassengerMotions(ServerLevel server) {
		Frame frame = frame(server);
		if (frame != null) {
			frame.passengers.forEach((entity, start) -> recordMotion(server, frame, entity, start));
			frame.passengers.clear();
		}
		finishWakeSamples(server);
	}

	private static void recordMotion(ServerLevel server, Frame frame, Entity entity, Sample start) {
		if (entity.isRemoved() || entity.level() != server || !start.isContinuous(entity)) {
			return;
		}
		Sample current = new Sample().capture(entity);
		if (!start.matchesShape(entity)) {
			frame.motions.remove(entity);
			return;
		}
		if (start.sameShapeAndPose(current)) {
			return;
		}
		OrientedBox end = EntityContactBoxes.at(entity);
		OrientedBox startBox = start.restoreBox(entity, current, end);
		if (startBox.halfExtents().distanceToSqr(end.halfExtents()) > 1.0E-14) {
			return;
		}
		AABB bounds = sweptBounds(startBox, end);
		frame.motions.put(entity, new Motion(start, startBox, end, bounds));
		var sections = new SectionRange(bounds);
		if (sections.isBounded()) {
			sections.forEach(key -> {
				List<Entity> occupants = frame.sections.get(key);
				if (occupants == null) {
					occupants = new ArrayList<>();
					frame.sections.put(key, occupants);
				}
				occupants.add(entity);
			});
		} else {
			frame.largeMotions.add(entity);
		}
	}

	private static AABB sweptBounds(OrientedBox start, OrientedBox end) {
		double radius = Math.max(start.halfExtents().length(), end.halfExtents().length());
		return new AABB(start.center(), end.center()).inflate(radius + 1.0E-7);
	}

	private static @Nullable Frame frame(ServerLevel server) {
		Frame frame = FRAMES.get(server);
		return frame != null && frame.tick == PhysicsWorld.tick(server) ? frame : null;
	}

	private static boolean samePose(OrientedBox first, OrientedBox second) {
		return first.center().equals(second.center())
				&& first.axisX().equals(second.axisX())
				&& first.axisY().equals(second.axisY())
				&& first.axisZ().equals(second.axisZ());
	}

	public static Vec3 playerStep(ServerPlayer player) {
		PlayerStep step = PLAYER_STEPS.get(player);
		if (step == null || step.tick != PhysicsWorld.tick(player) || step.teleport != teleportSequence(player)) {
			return Vec3.ZERO;
		}
		return step.movement;
	}

	private static int teleportSequence(ServerPlayer player) {
		return ((ServerPlayerTeleportSequenceAccessor) player.connection).yearEcho$getTeleportSequence();
	}

	private static class PlayerStep {
		private int tick;
		private int teleport;
		private Vec3 position;
		private Vec3 movement;

		private void sample(ServerPlayer player, int now) {
			int sequence = teleportSequence(player);
			Vec3 current = player.position();
			movement = Vec3.ZERO;
			if (position != null && tick == now - 1 && sequence == teleport) {
				if (current.x != position.x || current.z != position.z) {
					movement = new Vec3(current.x - position.x, 0, current.z - position.z);
				}
			}
			position = current;
			teleport = sequence;
			tick = now;
		}
	}

	private static class Frame {
		private final int tick;
		private boolean allEntities;
		private final Set<Entity> segmented = new LinkedHashSet<>();
		private final Map<Entity, Sample> starts = new IdentityHashMap<>();
		private final Map<Entity, Sample> passengers = new IdentityHashMap<>();
		private final Map<Entity, Motion> motions = new IdentityHashMap<>();
		private final Long2ObjectOpenHashMap<List<Entity>> sections = new Long2ObjectOpenHashMap<>();
		private final List<Entity> largeMotions = new ArrayList<>();

		private Frame(int tick) {
			this.tick = tick;
		}
	}

	private static class Sample {
		private final Quaternionf rotation = new Quaternionf();
		private boolean oriented;
		private float width;
		private float height;
		private boolean alternateShape;
		private AABB bounds;
		private Vec3 position;
		private int teleport;
		private @Nullable Entity vehicle;

		private static OrientedBox rotateBox(OrientedBox box, Vec3 from, Vec3 to, Quaternionf rotation) {
			return new OrientedBox(to.add(rotate(box.center().subtract(from), rotation)), box.halfExtents(),
					rotate(box.axisX(), rotation), rotate(box.axisY(), rotation), rotate(box.axisZ(), rotation));
		}

		private static Vec3 rotate(Vec3 vector, Quaternionf rotation) {
			Vector3f result = rotation.transform(vector.toVector3f());
			return new Vec3(result.x, result.y, result.z);
		}

		private static boolean alternateShape(Entity entity) {
			return entity instanceof FlyingBasinEntity basin && basin.isBucket();
		}

		private Sample capture(Entity entity) {
			oriented = entity instanceof IPhysicsBody && !(entity instanceof ISegmentedBody);
			if (entity instanceof PhysicsPropEntity prop) {
				prop.copyPhysicsRotation(rotation);
			} else {
				if (oriented) {
					rotation.set(((IPhysicsBody) entity).getPhysicsRotation(1));
				}
			}
			width = entity.getBbWidth();
			height = entity.getBbHeight();
			alternateShape = alternateShape(entity);
			this.bounds = entity.getBoundingBox();
			this.position = entity.position();
			this.teleport = entity instanceof ServerPlayer player ? teleportSequence(player) : 0;
			this.vehicle = entity.getVehicle();
			return this;
		}

		private AABB sweptBounds(Sample previous) {
			if (!oriented || rotation.equals(previous.rotation)) {
				return bounds.minmax(previous.bounds);
			}
			double radius = Math.max(previous.radiusFromPosition(), radiusFromPosition());
			return new AABB(previous.position, position).inflate(radius * 2.0);
		}

		private double radiusFromPosition() {
			double reachX = Math.max(Math.abs(bounds.minX - position.x), Math.abs(bounds.maxX - position.x));
			double reachY = Math.max(Math.abs(bounds.minY - position.y), Math.abs(bounds.maxY - position.y));
			double reachZ = Math.max(Math.abs(bounds.minZ - position.z), Math.abs(bounds.maxZ - position.z));
			return Math.sqrt(reachX * reachX + reachY * reachY + reachZ * reachZ);
		}

		private OrientedBox restoreBox(Entity entity, Sample current, OrientedBox end) {
			if (!oriented) {
				return OrientedBox.fromAabb(bounds);
			}
			if (rotation.equals(current.rotation)) {
				return end.move(position.subtract(current.position));
			}
			Quaternionf delta = new Quaternionf(current.rotation).conjugate().premul(rotation);
			double pivotY = EntityContactBoxes.pivotY((IPhysicsBody) entity);
			Vec3 currentPivot = current.position.add(0.0, pivotY, 0.0);
			Vec3 previousPivot = position.add(0.0, pivotY, 0.0);
			OrientedBox restored = rotateBox(end, currentPivot, previousPivot, delta);
			return end.isHollow() ? restored.withParts(end.parts().stream()
					.map(part -> rotateBox(part, currentPivot, previousPivot, delta)).toList()) : restored;
		}

		private boolean sameShapeAndPose(Sample current) {
			return width == current.width && height == current.height && alternateShape == current.alternateShape
					&& bounds.equals(current.bounds) && (!oriented || rotation.equals(current.rotation));
		}

		private boolean matchesShape(Entity entity) {
			return width == entity.getBbWidth() && height == entity.getBbHeight()
					&& alternateShape == alternateShape(entity);
		}

		private boolean isContinuous(Entity entity, Sample current) {
			return isContinuous(entity) || !(entity instanceof ServerPlayer)
					&& vehicle != null && vehicle == current.vehicle && position.distanceToSqr(current.position) <= 64.0;
		}

		private boolean isContinuous(Entity entity) {
			return entity instanceof ServerPlayer player ? teleport == teleportSequence(player)
					: position.equals(entity.position())
					|| (position.x == entity.xo && position.y == entity.yo && position.z == entity.zo);
		}
	}

	private static class WakeState {
		private final Map<Entity, OrientedBox> sleepers = new IdentityHashMap<>();
		private final Long2ObjectOpenHashMap<Set<Entity>> sections = new Long2ObjectOpenHashMap<>();
		private final Set<Entity> large = new LinkedHashSet<>();
		private final Map<Entity, Sample> samples = new IdentityHashMap<>();
		private final Set<Entity> landings = new LinkedHashSet<>();
		private final Set<Entity> passengers = new LinkedHashSet<>();
		private final Set<PhysicsPropEntity> freeWakes = new LinkedHashSet<>();
		private Sample scratch = new Sample();

		private Collection<Entity> candidates(SectionRange range) {
			if (!range.isBounded()) {
				return new ArrayList<>(sleepers.keySet());
			}
			// 唤醒会移除同组成员，遍历前保留快照。单区段内的实体已经去重。
			if (large.isEmpty() && range.isSingle()) {
				Set<Entity> occupants = sections.get(SectionPos.asLong(range.minX, range.minY, range.minZ));
				return occupants == null ? List.of() : new ArrayList<>(occupants);
			}

			Set<Entity> result = null;
			for (int x = range.minX; x <= range.maxX; x++) {
				for (int y = range.minY; y <= range.maxY; y++) {
					result = collectRow(range, x, y, result);
				}
			}
			if (result != null) {
				return result;
			}

			return large.isEmpty() ? List.of() : new ArrayList<>(large);
		}

		private @Nullable Set<Entity> collectRow(SectionRange range, int x, int y, @Nullable Set<Entity> result) {
			for (int z = range.minZ; z <= range.maxZ; z++) {
				Set<Entity> occupants = sections.get(SectionPos.asLong(x, y, z));
				if (occupants == null) {
					continue;
				}

				if (result == null) {
					result = new LinkedHashSet<>(large);
				}
				result.addAll(occupants);
			}
			return result;
		}

		private void removeSleeper(Entity prop) {
			OrientedBox box = sleepers.remove(prop);
			if (box == null || large.remove(prop)) {
				return;
			}
			new SectionRange(box.bounds().inflate(CONTACT_EPSILON)).forEach(key -> {
				Set<Entity> occupants = sections.get(key);
				if (occupants != null && occupants.remove(prop) && occupants.isEmpty()) {
					sections.remove(key);
				}
			});
		}
	}

	private record Motion(Sample start, OrientedBox startBox, OrientedBox end, AABB bounds) {
	}

	private static class SectionRange {
		private final int minX;
		private final int minY;
		private final int minZ;
		private final int maxX;
		private final int maxY;
		private final int maxZ;

		private SectionRange(AABB bounds) {
			minX = SectionPos.blockToSectionCoord(bounds.minX);
			minY = SectionPos.blockToSectionCoord(bounds.minY);
			minZ = SectionPos.blockToSectionCoord(bounds.minZ);
			maxX = SectionPos.blockToSectionCoord(bounds.maxX);
			maxY = SectionPos.blockToSectionCoord(bounds.maxY);
			maxZ = SectionPos.blockToSectionCoord(bounds.maxZ);
		}

		private boolean isSingle() {
			return minX == maxX && minY == maxY && minZ == maxZ;
		}

		private boolean isBounded() {
			long width = (long) maxX - minX + 1;
			long height = (long) maxY - minY + 1;
			long depth = (long) maxZ - minZ + 1;
			return width <= MAX_SECTIONS && height <= MAX_SECTIONS && depth <= MAX_SECTIONS
					&& width * height * depth <= MAX_SECTIONS;
		}

		private void forEach(LongConsumer consumer) {
			for (int x = minX; x <= maxX; x++) {
				for (int y = minY; y <= maxY; y++) {
					for (int z = minZ; z <= maxZ; z++) {
						consumer.accept(SectionPos.asLong(x, y, z));
					}
				}
			}
		}
	}
}
