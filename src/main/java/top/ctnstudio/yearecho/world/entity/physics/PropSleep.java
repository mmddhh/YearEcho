package top.ctnstudio.yearecho.world.entity.physics;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.server.physics.EntityMotion;
import top.ctnstudio.yearecho.server.physics.PropTicks;

/** 保持安静的采样窗口、休眠时支撑快照及同组唤醒。 */
class PropSleep {
	private @Nullable PropRestState rest;
	private @Nullable AABB supportBounds;
	private @Nullable Set<PhysicsPropEntity> riders;
	private boolean sleeping;
	private long skippedTick = Long.MIN_VALUE;

	boolean sleeping() {
		return sleeping;
	}

	void skipped(long tick) {
		skippedTick = tick;
	}

	boolean resume(PhysicsPropEntity body) {
		if (skippedTick != body.level().getGameTime() || sleeping || !body.respondsToPhysics() || body.usesRopeSolver()) {
			return false;
		}

		skippedTick = Long.MIN_VALUE;
		return true;
	}

	void wake(PhysicsPropEntity body) {
		rest = null;
		if (!sleeping) {
			return;
		}

		// 先退出休眠，再通知其他成员，避免支撑链递归唤醒自身。
		sleeping = false;
		supportBounds = null;
		EntityMotion.untrackSleeping(body);
		if (body.topSupport() instanceof PhysicsPropEntity prop && prop.sleepState.riders != null) {
			prop.sleepState.riders.remove(body);
		}
		PropTicks.wakeSleepingGroup(body);
		if (riders != null && !riders.isEmpty()) {
			for (PhysicsPropEntity rider : List.copyOf(riders)) {
				rider.wakePhysics();
			}
		}
		if (skippedTick == body.level().getGameTime() && !body.isRemoved()) {
			EntityMotion.queueFreeWake(body);
		}
	}

	boolean observe(PhysicsPropEntity body, Quaternionf rotation, boolean supported, double ropeExcess) {
		if (!supported || ropeExcess > PropRestState.TOLERANCE || !body.respondsToPhysics() || !body.quietForSleep()) {
			rest = null;
			return false;
		}

		Entity anchor = body.sleepAnchor();
		if (body.ropeAnchorId() != null && (anchor == null || !anchor.isAlive())) {
			rest = null;
			return false;
		}

		long tick = body.level().getGameTime();
		Vec3 anchorPoint = anchor == null ? null : body.ropeAnchorPoint(anchor);
		Vec3 supportPoint = body.supportSample();
		if (rest == null || !rest.continuous(tick)
				|| rest.hasDrifted(body.position(), rotation, radius(body), anchorPoint, supportPoint)) {
			rest = new PropRestState(body.position(), rotation, anchorPoint, supportPoint, tick);
		}
		if (!rest.ready(tick)) {
			return false;
		}
		if (!rest.watchBlocks(body.level(), body.getBoundingBox())) {
			rest = null;
			return false;
		}
		return true;
	}

	void enter(PhysicsPropEntity body, Quaternionf rotation) {
		if (sleeping || rest == null) {
			return;
		}

		Entity anchor = body.sleepAnchor();
		rest.markSleeping(body.position(), rotation, anchor == null ? null : body.ropeAnchorPoint(anchor), body.supportSample());
		Entity support = body.topSupport();
		supportBounds = support == null ? null : support.getBoundingBox();
		body.stopForSleep();
		sleeping = true;
		if (support instanceof PhysicsPropEntity prop) {
			if (prop.sleepState.riders == null) {
				prop.sleepState.riders = new HashSet<>();
			}
			prop.sleepState.riders.add(body);
		}
		EntityMotion.trackSleeping(body);
	}

	boolean validate(PhysicsPropEntity body, Quaternionf rotation) {
		if (!sleeping) {
			return false;
		}

		Entity anchor = body.sleepAnchor();
		if (anchor != null && !(anchor instanceof PhysicsPropEntity prop && prop.isPhysicsSleeping())) {
			body.previousRopeAnchorPoint(anchor);
		}
		if (!valid(body, rotation, anchor)) {
			wake(body);
		}
		return sleeping;
	}

	private boolean valid(PhysicsPropEntity body, Quaternionf rotation, @Nullable Entity anchor) {
		if (rest == null || !body.respondsToPhysics()) {
			return false;
		}
		if (body.ropeAnchorId() != null && (anchor == null || !anchor.isAlive())) {
			return false;
		}

		Entity support = body.topSupport();
		if (support != null && (!body.canStandOn(support) || !sameSupportSize(support.getBoundingBox()))) {
			return false;
		}

		Vec3 point = anchor == null ? null : body.ropeAnchorPoint(anchor);
		return !rest.hasDrifted(body.position(), rotation, radius(body), point, body.supportSample())
				&& rest.blocksUnchanged(body.level());
	}

	private boolean sameSupportSize(AABB current) {
		return supportBounds != null
				&& Math.abs(current.getXsize() - supportBounds.getXsize()) <= PropRestState.TOLERANCE
				&& Math.abs(current.getYsize() - supportBounds.getYsize()) <= PropRestState.TOLERANCE
				&& Math.abs(current.getZsize() - supportBounds.getZsize()) <= PropRestState.TOLERANCE;
	}

	private static double radius(PhysicsPropEntity body) {
		AABB bounds = body.getBoundingBox();
		return 0.5 * Math.sqrt(bounds.getXsize() * bounds.getXsize() + bounds.getYsize() * bounds.getYsize()
				+ bounds.getZsize() * bounds.getZsize());
	}
}
