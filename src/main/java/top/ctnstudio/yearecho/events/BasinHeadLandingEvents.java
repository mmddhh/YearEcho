package top.ctnstudio.yearecho.events;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.mixin.entity.ServerPlayerTeleportSequenceAccessor;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.OrientedBox;
import top.ctnstudio.yearecho.util.entity.BasinHeadLandingUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

public final class BasinHeadLandingEvents {
	private static final Map<Level, Set<PhysicsPropEntity>> PROPS = new IdentityHashMap<>();
	private static final Map<Level, Set<FlyingBasinEntity>> BASINS = new IdentityHashMap<>();
	private static final Map<ServerLevel, LevelSample> SAMPLES = new IdentityHashMap<>();

	public static void trackProp(PhysicsPropEntity prop) {
		synchronized (PROPS) {
			PROPS.computeIfAbsent(prop.level(), ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(prop);
			if (prop instanceof FlyingBasinEntity basin) {
				BASINS.computeIfAbsent(prop.level(), ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(basin);
			}
		}
	}

	public static void untrackProp(PhysicsPropEntity prop) {
		Level level = prop.level();
		synchronized (PROPS) {
			Set<PhysicsPropEntity> props = PROPS.get(level);
			if (props != null && props.remove(prop) && props.isEmpty()) {
				PROPS.remove(level);
			}
			if (prop instanceof FlyingBasinEntity basin) {
				Set<FlyingBasinEntity> basins = BASINS.get(level);
				if (basins != null && basins.remove(basin) && basins.isEmpty()) {
					BASINS.remove(level);
				}
			}
		}
	}

	public static void levelUnloaded(Level level) {
		synchronized (PROPS) {
			PROPS.remove(level);
			BASINS.remove(level);
		}
		if (level instanceof ServerLevel server) {
			SAMPLES.remove(server);
		}
	}

	public static boolean hasProps(Level level) {
		synchronized (PROPS) {
			return PROPS.containsKey(level);
		}
	}

	public static List<PhysicsPropEntity> nearby(Level level, AABB bounds) {
		return level.getEntitiesOfClass(PhysicsPropEntity.class, bounds.inflate(EntityContactBoxes.BROAD_PHASE_MARGIN),
				prop -> prop.isAlive() && EntityContactBoxes.at(prop).bounds().intersects(bounds));
	}

	private static boolean hasActiveBasin(ServerLevel level) {
		List<FlyingBasinEntity> snapshot;
		synchronized (PROPS) {
			Set<FlyingBasinEntity> basins = BASINS.get(level);
			if (basins == null || basins.isEmpty()) {
				return false;
			}
			snapshot = List.copyOf(basins);
		}
		return snapshot.stream().anyMatch(FlyingBasinEntity::needsMotionSampling);
	}

	public static void beforeLevelTick(LevelTickEvent.Pre event) {
		if (!(event.getLevel() instanceof ServerLevel server) || !hasActiveBasin(server)) {
			return;
		}
		EntityMotionEvents.activate(server);
	}

	public static boolean queue(
			ServerLevel server,
			OrientedBox start, OrientedBox end,
			boolean impact,
			BiConsumer<List<ServerPlayer>, List<LivingEntity>> resolve) {
		EntityMotionEvents.activate(server);
		LevelSample sample = SAMPLES.computeIfAbsent(server, ignored -> new LevelSample());
		sample.landings.add(new Landing(start, end, impact, resolve));
		return true;
	}

	public static @Nullable OrientedBox startBox(ServerLevel server, Entity entity, OrientedBox current) {
		return EntityMotionEvents.startBox(server, entity, current);
	}

	public static List<FlyingBasinEntity> movingBasins(ServerLevel server, AABB bounds) {
		return EntityMotionEvents.movingThrough(server, bounds).stream()
				.filter(FlyingBasinEntity.class::isInstance).map(FlyingBasinEntity.class::cast).toList();
	}

	public static void queueCarrierCatch(ServerLevel server, Runnable resolve) {
		SAMPLES.computeIfAbsent(server, ignored -> new LevelSample()).carrierCatches.add(resolve);
	}

	public static boolean isContinuous(Entity entity, Vec3 start) {
		return !entity.position().equals(start) && (entity.xo != start.x || entity.yo != start.y || entity.zo != start.z);
	}

	static void finishPending(ServerLevel server) {
		LevelSample sample = SAMPLES.get(server);
		if (sample == null) {
			return;
		}
		try {
			sample.carrierCatches.forEach(Runnable::run);
			resolveLandings(server, sample);
		} finally {
			SAMPLES.remove(server);
		}
	}

	private static void resolveLandings(ServerLevel server, LevelSample sample) {
		if (sample.landings.isEmpty()) {
			return;
		}
		Map<LivingEntity, LivingMotion> motions = new IdentityHashMap<>();
		for (Landing landing : sample.landings) {
			List<ServerPlayer> heads = new ArrayList<>();
			List<LivingEntity> impacts = new ArrayList<>();
			var candidates = new LinkedHashSet<Entity>(server.getEntitiesOfClass(LivingEntity.class, landing.bounds));
			candidates.addAll(EntityMotionEvents.movingThrough(server, landing.bounds));
			for (Entity entity : candidates) {
				if (!(entity instanceof LivingEntity target) || target.level() != server || !target.isAlive()
						|| target.isSpectator() || EntityMotionEvents.isDiscontinuous(server, target)) {
					continue;
				}
				LivingMotion motion = motions.computeIfAbsent(target, living -> new LivingMotion(server, living));
				if (!landing.bounds.intersects(motion.bounds) || !motion.isCurrent()) {
					continue;
				}
				if (target instanceof ServerPlayer player
						&& BasinHeadLandingUtil.crossesHeadFromAbove(landing.start, landing.end, motion.start, motion.end)) {
					heads.add(player);
				}
				if (landing.impact && Double.isFinite(landing.start.sweep(landing.end, motion.start, motion.end))) {
					impacts.add(target);
				}
			}
			heads.sort(Comparator.comparingInt(Entity::getId));
			landing.resolve.accept(heads, impacts);
		}
	}

	private static int teleportSequence(ServerPlayer player) {
		return ((ServerPlayerTeleportSequenceAccessor) player.connection).yearEcho$getTeleportSequence();
	}

	private static final class LevelSample {
		private final List<Landing> landings = new ArrayList<>();
		private final List<Runnable> carrierCatches = new ArrayList<>();
	}

	private static final class LivingMotion {
		private final LivingEntity target;
		private final OrientedBox start;
		private final OrientedBox end;
		private final AABB bounds;
		private final Vec3 position;
		private final int teleport;

		private LivingMotion(ServerLevel server, LivingEntity target) {
			this.target = target;
			this.end = EntityContactBoxes.at(target);
			OrientedBox sampledStart = EntityMotionEvents.startBox(server, target, end);
			this.start = sampledStart == null ? end : sampledStart;
			this.bounds = BasinHeadLandingUtil.sweptBounds(start, end);
			this.position = target.position();
			this.teleport = target instanceof ServerPlayer player ? teleportSequence(player) : 0;
		}

		private boolean isCurrent() {
			return target.position().equals(position)
					&& (!(target instanceof ServerPlayer player) || teleport == teleportSequence(player));
		}
	}

	private static final class Landing {
		private final OrientedBox start;
		private final OrientedBox end;
		private final AABB bounds;
		private final boolean impact;
		private final BiConsumer<List<ServerPlayer>, List<LivingEntity>> resolve;

		private Landing(OrientedBox start, OrientedBox end, boolean impact,
		                BiConsumer<List<ServerPlayer>, List<LivingEntity>> resolve) {
			this.start = start;
			this.end = end;
			this.bounds = BasinHeadLandingUtil.sweptBounds(start, end);
			this.impact = impact;
			this.resolve = resolve;
		}
	}
}
