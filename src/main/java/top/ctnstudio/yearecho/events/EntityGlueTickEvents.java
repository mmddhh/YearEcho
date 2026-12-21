package top.ctnstudio.yearecho.events;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.common.entity.physics.PropRopeSolver;
import top.ctnstudio.yearecho.server.physics.PropIslands;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class EntityGlueTickEvents {
	private static final Map<ServerLevel, Participants> LEVELS = new IdentityHashMap<>();

	public static void deferFixed(ServerLevel level, PhysicsPropEntity prop) {
		LEVELS.computeIfAbsent(level, ignored -> new Participants()).fixed.add(prop);
	}

	public static void defer(ServerLevel level, PhysicsPropEntity prop) {
		LEVELS.computeIfAbsent(level, ignored -> new Participants()).pending.add(prop);
	}

	public static boolean afterMotion(ServerLevel level, PhysicsPropEntity prop, Runnable action) {
		Participants participants = LEVELS.get(level);
		if (participants == null || !participants.pending.contains(prop)) {
			return false;
		}
		participants.afterMotion.merge(prop, action, (first, next) -> () -> {
			first.run();
			if (!prop.isRemoved()) {
				next.run();
			}
		});
		return true;
	}

	public static boolean isRopeParent(PhysicsPropEntity prop) {
		//noinspection SuspiciousMethodCalls
		Participants participants = LEVELS.get(prop.level());
		return participants != null && participants.children.containsKey(prop.getUUID());
	}

	public static void track(ServerLevel level, PhysicsPropEntity prop) {
		if (prop.isAddedToLevel()) {
			register(level, prop);
			wakeForTopologyChange(level, prop);
		}
	}

	private static void wakeForTopologyChange(ServerLevel level, PhysicsPropEntity prop) {
		prop.wakePhysics();
		UUID anchorId = prop.ropeAnchorId();
		if (anchorId != null && level.getEntity(anchorId) instanceof PhysicsPropEntity anchor) {
			anchor.wakePhysics();
		}
	}

	public static void wakeSleepingGroup(PhysicsPropEntity prop) {
		//noinspection SuspiciousMethodCalls
		Participants participants = LEVELS.get(prop.level());
		if (participants == null) {
			return;
		}
		SleepingGroup group = participants.sleeping.get(prop);
		if (group != null) {
			for (PhysicsPropEntity member : group.members) {
				participants.sleeping.remove(member);
			}
			for (PhysicsPropEntity member : group.members) {
				if (member != prop && !member.isRemoved() && member.level() == prop.level()) {
					member.wakePhysics();
				}
			}
		}
	}

	public static void sleepGroup(ServerLevel level, List<PhysicsPropEntity> members) {
		Participants participants = LEVELS.get(level);
		if (participants == null) {
			return;
		}
		SleepingGroup group = new SleepingGroup(members);
		for (PhysicsPropEntity member : members) {
			participants.sleeping.put(member, group);
		}
		for (PhysicsPropEntity member : members) {
			member.sleepPhysics();
			PropRopeSolver.forgetMotion(member);
		}
	}

	private static void register(ServerLevel level, PhysicsPropEntity prop) {
		if (prop.isRigidlyAttached()) {
			return;
		}
		UUID anchor = prop.ropeAnchorId();
		if (anchor != null) {
			LEVELS.computeIfAbsent(level, ignored -> new Participants()).children
					.computeIfAbsent(anchor, ignored -> new LinkedHashSet<>()).add(prop.getUUID());
		}
	}

	public static void untrack(ServerLevel level, PhysicsPropEntity prop) {
		wakeForTopologyChange(level, prop);
		Participants participants = LEVELS.get(level);
		if (participants == null) {
			return;
		}
		UUID anchor = prop.ropeAnchorId();
		Set<UUID> children = participants.children.get(anchor);
		if (children != null && children.remove(prop.getUUID()) && children.isEmpty()) {
			participants.children.remove(anchor);
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void joined(EntityJoinLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof PhysicsPropEntity prop) {
			register(level, prop);
			if (prop.isGlued()) {
				wakeForTopologyChange(level, prop);
			}
		}
	}

	@SubscribeEvent
	public static void left(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel level) {
			Participants participants = LEVELS.get(level);
			if (event.getEntity() instanceof PhysicsPropEntity prop) {
				untrack(level, prop);
				PropRopeSolver.forgetMotion(prop);
			}
			if (participants != null && event.getEntity() instanceof PhysicsPropEntity prop) {
				participants.pending.remove(prop);
				participants.fixed.remove(prop);
				participants.afterMotion.remove(prop);
			}
			if (participants != null) {
				Set<UUID> children = participants.children.get(event.getEntity().getUUID());
				if (children != null) {
					for (UUID child : List.copyOf(children)) {
						if (level.getEntity(child) instanceof PhysicsPropEntity prop) {
							prop.wakePhysics();
						}
					}
				}
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void afterLevelTick(LevelTickEvent.Post event) {
		if (!(event.getLevel() instanceof ServerLevel level)) {
			return;
		}
		Participants participants = LEVELS.get(level);
		if (participants == null) {
			return;
		}
		validateSleepingGroups(level, participants);
		if (participants.pending.isEmpty() && participants.fixed.isEmpty()) {
			return;
		}
		var bodies = new ArrayList<>(participants.pending);
		participants.afterMotion.keySet().removeIf(prop -> prop.isRemoved() || prop.level() != level);
		participants.pending.clear();
		bodies.removeIf(prop -> prop.isRemoved() || prop.level() != level);
		bodies.sort(Comparator.comparing(PhysicsPropEntity::getUUID));
		if (!bodies.isEmpty()) {
			PropIslands.step(level, bodies, participants.sleeping);
		}
		// 父实体可能在子实体之后才更新，也可能刚完成一次物理模拟。
		var chain = new ArrayDeque<PhysicsPropEntity>();
		for (PhysicsPropEntity child : List.copyOf(participants.fixed)) {
			while (participants.fixed.remove(child)) {
				chain.push(child);
				UUID parent = child.ropeAnchorId();
				if (parent == null || !(level.getEntity(parent) instanceof PhysicsPropEntity prop)) {
					break;
				}
				child = prop;
			}
			while (!chain.isEmpty()) {
				chain.pop().followFixedAnchor();
			}
		}
		for (PhysicsPropEntity prop : bodies) {
			EntityMotionEvents.afterEntityTick(prop);
			Runnable action = participants.afterMotion.remove(prop);
			if (action != null && !prop.isRemoved()) {
				action.run();
			}
		}
	}

	private static void validateSleepingGroups(ServerLevel level, Participants participants) {
		if (participants.sleeping.isEmpty()) {
			return;
		}
		for (PhysicsPropEntity member : List.copyOf(participants.sleeping.keySet())) {
			if (!participants.sleeping.containsKey(member)) {
				continue;
			}
			if (!participants.pending.contains(member) || !member.isAlive()
					|| member.level() != level) {
				member.wakePhysics();
			} else {
				member.validatePhysicsSleep();
			}
			if (!member.isPhysicsSleeping()) {
				wakeSleepingGroup(member);
			}
		}
	}

	@SubscribeEvent
	public static void onLevelUnload(LevelEvent.Unload event) {
		if (event.getLevel() instanceof ServerLevel level) {
			Participants participants = LEVELS.remove(level);
			if (participants != null) {
				for (PhysicsPropEntity member : participants.sleeping.keySet()) {
					member.wakePhysics();
					PropRopeSolver.forgetMotion(member);
				}
			}
		}
	}

	private record SleepingGroup(List<PhysicsPropEntity> members) {
		private SleepingGroup(List<PhysicsPropEntity> members) {
			this.members = List.copyOf(members);
		}
	}

	private static final class Participants {
		final Set<PhysicsPropEntity> pending = new LinkedHashSet<>();
		final Set<PhysicsPropEntity> fixed = new LinkedHashSet<>();
		final Map<PhysicsPropEntity, Runnable> afterMotion = new IdentityHashMap<>();
		final Map<UUID, Set<UUID>> children = new HashMap<>();
		final Map<PhysicsPropEntity, SleepingGroup> sleeping = new IdentityHashMap<>();
	}
}
