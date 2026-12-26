package top.ctnstudio.yearecho.server.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import top.ctnstudio.yearecho.api.physics.PhysicsEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.world.entity.physics.PropRopeSolver;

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

public class PropTicks {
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
		if (PhysicsEntities.added(prop)) {
			register(level, prop);
			wakeForTopologyChange(level, prop);
		}
	}

	private static void wakeForTopologyChange(ServerLevel level, PhysicsPropEntity prop) {
		prop.wakePhysics();
		UUID anchorId = prop.ropeAnchorId();
		if (anchorId != null && PhysicsWorld.find(level, anchorId) instanceof PhysicsPropEntity anchor) {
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
		if (group == null) {
			return;
		}

		// 先解除整组关系，避免成员在 wakePhysics 中递归唤醒同一组。
		participants.unregisterGroup(group);
		for (PhysicsPropEntity member : group.members) {
			if (member != prop && !member.isRemoved() && member.level() == prop.level()) {
				member.wakePhysics();
			}
		}
	}

	public static void sleepGroup(ServerLevel level, List<PhysicsPropEntity> members) {
		Participants participants = LEVELS.get(level);
		if (participants == null) {
			return;
		}
		participants.registerGroup(new SleepingGroup(members));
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

	static void joined(ServerLevel level, PhysicsPropEntity prop) {
		register(level, prop);
		if (prop.isGlued()) {
			wakeForTopologyChange(level, prop);
		}
	}

	static void left(ServerLevel level, Entity entity) {
		Participants participants = LEVELS.get(level);
		if (entity instanceof PhysicsPropEntity prop) {
			untrack(level, prop);
			PropRopeSolver.forgetMotion(prop);
			if (participants != null) {
				participants.pending.remove(prop);
				participants.fixed.remove(prop);
				participants.afterMotion.remove(prop);
			}
		}
		if (participants == null) {
			return;
		}

		Set<UUID> children = participants.children.get(entity.getUUID());
		if (children == null) {
			return;
		}

		for (UUID child : List.copyOf(children)) {
			if (PhysicsWorld.find(level, child) instanceof PhysicsPropEntity prop) {
				prop.wakePhysics();
			}
		}
	}

	static void afterLevelTick(ServerLevel level) {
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
		followAnchors(level, participants);
		for (PhysicsPropEntity prop : bodies) {
			EntityMotion.afterEntityTick(prop);
			Runnable action = participants.afterMotion.remove(prop);
			if (action != null && !prop.isRemoved()) {
				action.run();
			}
		}
	}

	private static void followAnchors(ServerLevel level, Participants participants) {
		// 父实体可能在子实体之后才更新，也可能刚完成一次物理模拟。
		var chain = new ArrayDeque<PhysicsPropEntity>();
		for (PhysicsPropEntity child : List.copyOf(participants.fixed)) {
			while (participants.fixed.remove(child)) {
				chain.push(child);
				UUID parent = child.ropeAnchorId();
				if (parent == null || !(PhysicsWorld.find(level, parent) instanceof PhysicsPropEntity prop)) {
					break;
				}
				child = prop;
			}
			while (!chain.isEmpty()) {
				chain.pop().followFixedAnchor();
			}
		}
	}

	private static void validateSleepingGroups(ServerLevel level, Participants participants) {
		for (PhysicsPropEntity member : participants.sleepingMembers()) {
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

	public static void levelUnloaded(ServerLevel level) {
		Participants participants = LEVELS.remove(level);
		if (participants == null) {
			return;
		}

		for (PhysicsPropEntity member : participants.sleeping.keySet()) {
			member.wakePhysics();
			PropRopeSolver.forgetMotion(member);
		}
	}

	private record SleepingGroup(List<PhysicsPropEntity> members) {
		private SleepingGroup(List<PhysicsPropEntity> members) {
			this.members = List.copyOf(members);
		}
	}

	private static class Participants {
		final Set<PhysicsPropEntity> pending = new LinkedHashSet<>();
		final Set<PhysicsPropEntity> fixed = new LinkedHashSet<>();
		final Map<PhysicsPropEntity, Runnable> afterMotion = new IdentityHashMap<>();
		final Map<UUID, Set<UUID>> children = new HashMap<>();
		final Map<PhysicsPropEntity, SleepingGroup> sleeping = new IdentityHashMap<>();

		private List<PhysicsPropEntity> sleepSnapshot = List.of();

		private void registerGroup(SleepingGroup group) {
			for (PhysicsPropEntity member : group.members) {
				sleeping.put(member, group);
			}
			sleepSnapshot = List.of();
		}

		private void unregisterGroup(SleepingGroup group) {
			for (PhysicsPropEntity member : group.members) {
				sleeping.remove(member);
			}
			sleepSnapshot = List.of();
		}

		// 校验过程中可能整组唤醒。成员不变时跨刻复用原快照。
		private List<PhysicsPropEntity> sleepingMembers() {
			if (sleepSnapshot.isEmpty() && !sleeping.isEmpty()) {
				sleepSnapshot = List.copyOf(sleeping.keySet());
			}
			return sleepSnapshot;
		}
	}
}
