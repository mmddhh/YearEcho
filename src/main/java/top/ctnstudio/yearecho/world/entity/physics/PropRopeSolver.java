package top.ctnstudio.yearecho.world.entity.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import top.ctnstudio.yearecho.api.physics.PhysicsEntities;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.physics.PhysicsMaterial;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.server.physics.PropTicks;
import top.ctnstudio.yearecho.util.collision.ContactManifold;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public class PropRopeSolver {
	public static final double MAX_SPEED = 16.0;
	private static final int SHORT_CHAIN_SUBSTEPS = 4;
	private static final int LONG_CHAIN_SUBSTEPS = 8;
	private static final int SHORT_CHAIN_LIMIT = 4;
	private static final int MAX_SUBSTEPS = 96;
	private static final int ITERATIONS = 5;

	private static final int MAX_POSITION_ITERATIONS = 32;
	private static final double ROPE_TOLERANCE = 0.001;
	private static final int DIRECT_PAIR_LIMIT = 4;
	private static final double ROPE_LENGTH = 0.06;
	private static final double ROPE_COMPLIANCE = 0.00002;
	private static final double MAX_SPIN = Math.PI;
	private static final double MAX_CONTACT_CORRECTION = 0.12;
	private static final double EPSILON = 1.0E-7;
	private static final Map<PhysicsPropEntity, MotionSample> LAST_MOTION =
			Collections.synchronizedMap(new WeakHashMap<>());

	public static void step(ServerLevel level, Collection<PhysicsPropEntity> props) {
		Map<PhysicsPropEntity, Body> bodies = new LinkedHashMap<>();
		for (PhysicsPropEntity prop : props) {
			if (prop.level() == level && prop.isAlive() && prop.ropeMovable()) {
				bodies.computeIfAbsent(prop, Body::new);
			}
		}
		if (bodies.isEmpty()) {
			return;
		}
		List<Body> dynamic = new ArrayList<>(bodies.values());
		List<Rope> ropes = new ArrayList<>(dynamic.size());
		int minimumSteps = connectRopes(level, bodies, ropes);
		int substeps = chooseSubsteps(dynamic, minimumSteps);
		ContactSet contacts = solveSubsteps(level, dynamic, bodies, ropes, substeps);
		writeBack(level, dynamic);
		sleepConnectedBodies(level, dynamic, ropes, contacts);
	}

	private static int connectRopes(ServerLevel level, Map<PhysicsPropEntity, Body> bodies, List<Rope> ropes) {
Map<Body, List<Rope>> children = new LinkedHashMap<>();
		for (Body child : bodies.values()) {
			Vec3 anchorPoint = child.prop.ropeFixedPoint();
			Body parent = null;
			Vec3 previousAnchorPoint = anchorPoint;
			if (child.prop.ropeAnchorId() != null) {
				Entity anchor = child.prop.isPhysicsSleeping()
						? PhysicsWorld.find(level, child.prop.ropeAnchorId()) : child.prop.resolveRopeAnchor(level);
				if (anchor == null || anchor == child.prop) {
					continue;
				}
				parent = anchor instanceof PhysicsPropEntity prop ? bodies.get(prop) : null;
				anchorPoint = child.prop.ropeAnchorPoint(anchor);
				previousAnchorPoint = anchorPoint;
				if (parent == null) {
					if (child.prop.isPhysicsSleeping()) {
						child.unsampledAnchor = anchor;
					} else {
						previousAnchorPoint = child.prop.previousRopeAnchorPoint(anchor);
					}
				}
			}
			if (anchorPoint != null) {
				Rope rope = new Rope(child, parent, anchorPoint, previousAnchorPoint);
				if (!child.prop.isPhysicsSleeping()) {
					rope.testExternalImpulse();
				}
				child.connection = rope;
				if (parent != null) {
					children.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(rope);
				}
				ropes.add(rope);
			}
		}
		return orderRopes(ropes, children);
	}

	private static int orderRopes(List<Rope> ropes, Map<Body, List<Rope>> children) {
		ArrayDeque<Rope> pending = new ArrayDeque<>();
		for (Rope rope : ropes) {
			if (rope.parent == null || rope.parent.connection == null) {
				pending.add(rope);
			}
		}
		ropes.clear();
		int substeps = SHORT_CHAIN_SUBSTEPS;
		for (int depth = 1; !pending.isEmpty(); depth++) {
			for (int remaining = pending.size(); remaining > 0; remaining--) {
				Rope rope = pending.removeFirst();
				if (depth > SHORT_CHAIN_LIMIT && !rope.child.prop.isPhysicsSleeping()) {
					substeps = LONG_CHAIN_SUBSTEPS;
				}
				ropes.add(rope);
				List<Rope> next = children.get(rope.child);
				if (next != null) {
					pending.addAll(next);
				}
			}
		}
		return substeps;
	}

	private static int chooseSubsteps(List<Body> dynamic, int minimumSteps) {
		int substeps = minimumSteps;
		for (Body body : dynamic) {
			if (body.prop.isPhysicsSleeping()) {
				continue;
			}
			Vec3 half = body.initialShell.halfExtents();
			double radius = half.length();
			double targetStep = Math.min(0.125, Math.max(0.06, Math.min(half.x, Math.min(half.y, half.z))));
			double travel = body.velocity.length() + body.acceleration.length()
					+ (body.spin.length() + body.applyInverseInertia(body.torque).length()) * radius;
			Rope connection = body.connection;
			if (connection != null && !connection.broken && connection.parent == null) {
				travel += connection.anchorPoint.distanceTo(connection.previousAnchorPoint);
			}
			substeps = Math.min(MAX_SUBSTEPS, Math.max(substeps, (int) Math.ceil(travel / targetStep * 2)));
		}
		return substeps;
	}

	private static ContactSet solveSubsteps(ServerLevel level, List<Body> dynamic,
											Map<PhysicsPropEntity, Body> bodies, List<Rope> ropes, int substeps) {
		double dt = 1.0 / substeps;
		for (Body body : dynamic) {
			body.setDamping(dt);
		}
		ContactGrid grid = dynamic.size() > DIRECT_PAIR_LIMIT ? new ContactGrid(dynamic) : null;
		ContactSet contacts = new ContactSet();
		List<Rope> taut = new ArrayList<>(ropes.size());
		for (int substep = 0; substep < substeps; substep++) {
			double progress = (substep + 1) * dt;
			for (Body body : dynamic) {
				if (!body.prop.isPhysicsSleeping()) {
					body.predict(dt);
				}
			}
			for (Rope rope : ropes) {
				rope.multiplier = 0.0;
				if (!rope.child.prop.isPhysicsSleeping()) {
					rope.testBreak(progress);
				}
			}
			contacts.clear();
			int iterations = solvePositions(level, dynamic, bodies, grid, contacts, ropes, progress, dt);
			solveVelocities(dynamic, contacts, ropes, taut, progress, Math.max(12, iterations),
					substep == 0 ? substeps : 0);
		}
		contacts.saveHistory(substeps);
		return contacts;
	}

	private static int solvePositions(ServerLevel level, List<Body> dynamic, Map<PhysicsPropEntity, Body> bodies,
									  @Nullable ContactGrid grid, ContactSet contacts, List<Rope> ropes,
									  double progress, double dt) {
		int iterations = ITERATIONS;
		for (int pass = 0; pass < iterations; pass++) {
			solveContacts(level, dynamic, bodies, grid, contacts);
			if (pass == 0) {
				for (Body body : dynamic) {
					body.travel = Vec3.ZERO;
				}
			}
			// 碰撞会唤醒休眠道具，必须在本轮碰撞处理后重新统计。
			Projection projection = projectRopes(ropes, pass, progress, dt);
			iterations = net.minecraft.util.Mth.clamp(projection.active * 3, ITERATIONS, MAX_POSITION_ITERATIONS);
			if (pass + 1 >= ITERATIONS && projection.error < ROPE_TOLERANCE) {
				break;
			}
		}
		// 相邻接触点可能拉动已处理的关节，交替投影直到剩余张力足够小。
		int passes = Math.min(ropes.size() * 2, MAX_POSITION_ITERATIONS);
		for (int pass = 0; pass < passes; pass++) {
			if (projectRopes(ropes, pass, progress, dt).error < ROPE_TOLERANCE) {
				break;
			}
		}
		return iterations;
	}

	private static Projection projectRopes(List<Rope> ropes, int pass, double progress, double dt) {
		double error = 0.0;
		int active = 0;
		for (int i = 0; i < ropes.size(); i++) {
			Rope rope = ropes.get((pass & 1) == 0 ? i : ropes.size() - 1 - i);
			if (rope.child.prop.isPhysicsSleeping()) {
				continue;
			}

			active++;
			error = Math.max(error, rope.project(progress, dt));
		}
		return new Projection(active, error);
	}

	private static void solveVelocities(List<Body> dynamic, ContactSet contacts, List<Rope> ropes,
									   List<Rope> taut, double progress, int iterations, int warmSubsteps) {
		prepareVelocities(dynamic, contacts, ropes, taut, progress);
		// 必须先为所有接触点记录碰撞前速度，不能让热启动影响反弹判定。
		if (warmSubsteps > 0) {
			contacts.warmStart(warmSubsteps);
		}
		if (taut.isEmpty() && contacts.ordered.isEmpty()) {
			return;
		}

		for (int pass = 0; pass < iterations; pass++) {
			for (int i = 0; i < taut.size(); i++) {
				taut.get((pass & 1) == 0 ? taut.size() - 1 - i : i).solveVelocity();
			}
			for (int i = 0; i < contacts.ordered.size(); i++) {
				contacts.ordered.get(i).applyImpulse();
			}
		}
	}

	private static void prepareVelocities(List<Body> dynamic, ContactSet contacts, List<Rope> ropes,
										  List<Rope> taut, double progress) {
		for (Body body : dynamic) {
			if (body.prop.isPhysicsSleeping()) {
				continue;
			}

			body.velocity = body.velocity.multiply(body.damping);
			body.spin = body.spin.scale(body.angularDamping);
		}
		for (Contact contact : contacts.ordered) {
			contact.prepare();
		}
		taut.clear();
		for (Rope rope : ropes) {
			if (!rope.child.prop.isPhysicsSleeping() && rope.prepareVelocity(progress)) {
				taut.add(rope);
			}
		}
	}

	private static void writeBack(ServerLevel level, List<Body> dynamic) {
		for (Body body : dynamic) {
			if (body.prop.isPhysicsSleeping() || !body.prop.ropeMovable()) {
				continue;
			}
			boolean grounded = body.grounded && body.velocity.y <= PhysicsPropEntity.GROUND_IMPACT_SPEED_Y;
			body.prop.applyRopeState(body.position(), body.rotation,
					body.resolvedVelocity(), limit(body.spin, MAX_SPIN).scale(180.0 / Math.PI), grounded);
			body.prop.setTopSupport(grounded ? body.supportEntity : null);
			sampleMotion(level, body);
			if (body.unsampledAnchor != null && body.connection != null && !body.connection.broken) {
				body.prop.previousRopeAnchorPoint(body.unsampledAnchor);
			}
		}
		for (Body body : dynamic) {
			if (!body.prop.isPhysicsSleeping() && body.prop.ropeMovable()) {
				body.reportImpact();
			}
		}
	}

	private static void sampleMotion(ServerLevel level, Body body) {
		PhysicsPropEntity prop = body.prop;
		LAST_MOTION.put(prop, new MotionSample(level.getGameTime(), prop.position(), body.rotation,
				prop.getDeltaMovement(), spinOf(prop), body.saved));
	}

	public static void forgetMotion(PhysicsPropEntity prop) {
		LAST_MOTION.remove(prop);
	}

	private static void sleepConnectedBodies(ServerLevel level, List<Body> bodies, List<Rope> ropes, ContactSet contacts) {
		SupportEdges supports = new SupportEdges(ropes.size() + contacts.ordered.size());
		for (Body body : bodies) {
			body.sleepCandidate = !body.prop.isPhysicsSleeping();
		}
		linkRopeSupports(ropes, supports);
		linkContactSupports(contacts, supports);
		propagateSupport(bodies, supports);
		commitSleepGroups(level, bodies);
	}

	private static void linkRopeSupports(List<Rope> ropes, SupportEdges supports) {
		for (Rope rope : ropes) {
			Body child = rope.child;
			if (!child.sleepCandidate || rope.broken) {
				continue;
			}
			Vec3 parentArm = rope.parent == null ? Vec3.ZERO : rotate(rope.parent.rotation, rope.anchorPoint);
			Vec3 childPoint = rope.child.center.add(rotate(rope.child.rotation, rope.childPoint));
			Vec3 lift = rope.anchorPosition(parentArm, 1.0).subtract(childPoint);
			child.ropeExcess = Math.max(0.0, lift.length() - rope.constraintLength);
			Body parent = rope.parent;
			boolean bearing = rope.multiplier > 0.0 && lift.y > EPSILON;
			if (parent != null && parent.sleepCandidate) {
				child.linkSleepComponent(parent);
				if (bearing) {
					supports.add(parent, child);
				}
				if (rope.multiplier > 0.0 && lift.y < -EPSILON) {
					supports.add(child, parent);
				}
				continue;
			}

			if (rope.parent == null && rope.anchorPoint.distanceToSqr(rope.previousAnchorPoint) <= EPSILON * EPSILON) {
				child.supported |= bearing;
			} else {
				child.blocked = true;
			}
		}
	}

	private static void linkContactSupports(ContactSet contacts, SupportEdges supports) {
		for (Contact contact : contacts.ordered) {
			Body first = contact.first;
			Body second = contact.second;
			if (!first.sleepCandidate) {
				continue;
			}
			if (second != null && second.sleepCandidate) {
				first.linkSleepComponent(second);
				if (contact.normal.y > 0.65) {
					supports.add(second, first);
				}
				if (contact.normal.y < -0.65) {
					supports.add(first, second);
				}
				continue;
			}

			if (contact.external == null && contact.second == null) {
				first.supported |= contact.normal.y > 0.65;
			} else {
				first.blocked = true;
			}
		}
	}

	private static void propagateSupport(List<Body> bodies, SupportEdges supports) {
		ArrayDeque<Body> queue = new ArrayDeque<>();
		for (Body body : bodies) {
			if (body.supported) {
				queue.add(body);
			}
		}
		while (!queue.isEmpty()) {
			for (int edge = queue.removeFirst().firstSupport; edge >= 0; edge = supports.next[edge]) {
				Body dependent = supports.targets[edge];
				if (!dependent.supported) {
					dependent.supported = true;
					queue.add(dependent);
				}
			}
		}
	}

	private static void commitSleepGroups(ServerLevel level, List<Body> bodies) {
		for (Body body : bodies) {
			if (!body.sleepCandidate) {
				continue;
			}
			PhysicsPropEntity prop = body.prop;
			boolean valid = prop.isAlive() && prop.ropeMovable()
					&& (!prop.isGlued() || (body.connection != null && !body.connection.broken));
			boolean supported = valid && body.supported && !body.blocked;
			boolean ready = prop.canSleepAfterMotion(supported, body.ropeExcess);
			body.sleepRoot().sleepReady &= supported && ready;
		}
		Map<Body, List<PhysicsPropEntity>> readyGroups = new LinkedHashMap<>();
		for (Body body : bodies) {
			if (body.sleepCandidate) {
				Body root = body.sleepRoot();
				if (root.sleepReady) {
					readyGroups.computeIfAbsent(root, ignored -> new ArrayList<>()).add(body.prop);
				}
			}
		}
		for (List<PhysicsPropEntity> members : readyGroups.values()) {
			PropTicks.sleepGroup(level, members);
		}
	}

	private static Vec3 spinOf(PhysicsPropEntity prop) {
		return new Vec3(prop.getAngVelX(), prop.getAngVelY(), prop.getAngVelZ()).scale(Math.PI / 180.0);
	}

	private static Vec3 externalPointDisplacement(Body body, Vec3 localPoint) {
		MotionSample sample = body.previous;
		Vec3 velocity = body.velocity;
		Vec3 spin = body.spin;
		if (sample != null) {
			velocity = velocity.subtract(sample.velocity);
			spin = spin.subtract(sample.spin);
		}
		Quaternionf freeRotation = new Quaternionf(body.rotation);
		turn(freeRotation, spin);
		return velocity.add(rotate(freeRotation, localPoint).subtract(rotate(body.rotation, localPoint)));
	}

	private static void solveContacts(
			ServerLevel level,
			List<Body> dynamic,
			Map<PhysicsPropEntity, Body> bodies,
			@Nullable ContactGrid grid,
			ContactSet contacts) {
		if (grid != null) {
			for (int index = 0; index < dynamic.size(); index++) {
				if (grid.enabled[index]) {
					grid.refresh(index);
				}
			}
		}
		for (int index = 0; index < dynamic.size(); index++) {
			Body body = dynamic.get(index);
			if (grid == null ? !body.prop.participatesInObbContact() : !grid.enabled[index]) {
				continue;
			}
			if (body.prop.isPhysicsSleeping()) {
				solveBodyPairs(dynamic, index, grid, contacts);
				continue;
			}
			body.refreshNeighborhood(level, bodies);
			for (OrientedBox block : body.blocks) {
				AABB blockBounds = block.bounds();
				if (body.sweptBounds().intersects(blockBounds)) {
					separate(body, null, null, blockBounds, block.parts(), contacts);
				}
			}
			solveBodyPairs(dynamic, index, grid, contacts);
			for (Entity other : body.neighbors) {
				if (other.isRemoved() || !body.sweptBounds().intersects(other.getBoundingBox())) {
					continue;
				}
				OrientedBox target = EntityContactBoxes.at(other);
				separate(body, null, other, other, target.parts(), contacts);
			}
			if (grid != null) {
				grid.refresh(index);
			}
		}
	}

	private static void solveBodyPairs(List<Body> dynamic, int index, @Nullable ContactGrid grid, ContactSet contacts) {
		Body body = dynamic.get(index);
		if (grid == null) {
			for (int otherIndex = index + 1; otherIndex < dynamic.size(); otherIndex++) {
				Body other = dynamic.get(otherIndex);
				if (other.prop.participatesInObbContact()) {
					solveBodyPair(body, other, contacts);
				}
			}
			return;
		}
		grid.refresh(index);
		BitSet candidates = grid.candidates(index);
		for (int otherIndex = candidates.nextSetBit(index + 1); otherIndex >= 0;
		     otherIndex = candidates.nextSetBit(otherIndex + 1)) {
			if (solveBodyPair(body, dynamic.get(otherIndex), contacts)) {
				grid.refresh(otherIndex);
				if (grid.refresh(index)) {
					grid.candidates(index);
				}
			}
		}
	}

	private static boolean solveBodyPair(Body body, Body other, ContactSet contacts) {
		if ((body.prop.isPhysicsSleeping()
				&& other.prop.isPhysicsSleeping())
				|| !body.sweptBounds().intersects(other.sweptBounds())) {
			return false;
		}
		if (body.prop.ignoresLaunchContact(other.prop) || other.prop.ignoresLaunchContact(body.prop)) {
			return false;
		}
		return separate(body, other, null, other, other.parts(), contacts);
	}

	private static boolean separate(
			Body body,
			@Nullable Body other,
			@Nullable Entity external,
			Object targetKey,
			List<OrientedBox> targets,
			ContactSet contacts) {
		Vec3 correction = null;
		OrientedBox ownPart = null;
		OrientedBox targetPart = null;
		int ownPartIndex = 0;
		int targetPartIndex = 0;
		Vec3 relative = other == null || other.travel == Vec3.ZERO ? body.travel : body.travel.subtract(other.travel);
		Vec3 reverse = relative == Vec3.ZERO ? Vec3.ZERO : relative.scale(-1);
		boolean sweep = relative.lengthSqr() > 1.0E-6;
		List<OrientedBox> parts = body.parts();
		for (int partIndex = 0; partIndex < parts.size(); partIndex++) {
			OrientedBox part = parts.get(partIndex);
			AABB partBounds = reverse == Vec3.ZERO ? part.bounds() : part.bounds().expandTowards(reverse);
			for (int index = 0; index < targets.size(); index++) {
				OrientedBox target = targets.get(index);
				if (!partBounds.intersects(target.bounds())) {
					continue;
				}
				Vec3 overlap = part.minimumTranslationVector(target);
				// 在目标的参考系中做扫掠检测。高速物体在这一步结束时可能已经相互远离。
				if (sweep && (overlap == null || relative.dot(overlap) >= 0)) {
					var hit = part.move(reverse).firstImpact(target, relative);
					if (hit != null) {
						double overshoot = -(1.0 - hit.time()) * relative.dot(hit.normal());
						overlap = hit.normal().scale(overshoot + 1.0E-4);
					}
				}
				if (overlap != null && (correction == null || overlap.lengthSqr() > correction.lengthSqr())) {
					correction = overlap;
					ownPart = part;
					targetPart = target;
					ownPartIndex = partIndex;
					targetPartIndex = index;
				}
			}
		}
		return correction != null && resolveContact(body, other, external, targetKey, ownPart, targetPart, ownPartIndex, targetPartIndex, correction, contacts);
	}

	private static boolean resolveContact(
			Body body,
			@Nullable Body other,
			@Nullable Entity external,
			Object targetKey,
			OrientedBox ownPart, OrientedBox targetPart,
			int ownPartIndex, int targetPartIndex,
			Vec3 correction,
			ContactSet contacts) {
		if (body.prop.isRemoved() || (other != null && other.prop.isRemoved())) {
			return false;
		}
		if (correction.lengthSqr() <= EPSILON * EPSILON) {
			return false;
		}
		if (external instanceof PhysicsPropEntity prop
				&& (prop.hasTopSupport(body.prop) || body.prop.defersToFreeLanding(prop, correction))) return false;

		double penetration = correction.length();
		Vec3 normal = correction.scale(1.0 / penetration);
		wakeParticipants(body, other, external);
		boolean fallingOnBlock = other == null && external == null && normal.y > 0.99 && body.velocity.y < 0;
		if (fallingOnBlock && body.prop.onGroundContact(body.bounds().move(correction))) {
			return true;
		}
		Vec3 centroid = contacts.addPatch(body, other, external, targetKey, ownPart, targetPart,
				ownPartIndex, targetPartIndex, normal);
		Vec3 ownArm = centroid.subtract(body.center);
		Vec3 otherArm = other == null ? Vec3.ZERO : centroid.subtract(other.center);
		double mass = effectiveMass(body, ownArm, other, otherArm, normal);
		double travel = body.travel.length() + (other == null ? 0 : other.travel.length());
		double impulse = Math.min(penetration, Math.max(MAX_CONTACT_CORRECTION, travel)) / mass;
		body.project(ownArm, normal.scale(impulse));
		if (other != null) {
			other.project(otherArm, normal.scale(-impulse));
			if (normal.y < -0.65) {
				other.grounded = true;
				other.supportEntity = body.prop;
			}
		}
		if (normal.y > 0.65) {
			body.grounded = true;
			body.supportEntity = other == null ? external : other.prop;
		}
		return true;
	}

	private static void wakeParticipants(Body body, @Nullable Body other, @Nullable Entity external) {
		if (body.prop.isPhysicsSleeping()) {
			body.prop.wakePhysics();
		}
		if (other != null && other.prop.isPhysicsSleeping()) {
			other.prop.wakePhysics();
		}
		if (external instanceof PhysicsPropEntity prop && prop.isPhysicsSleeping()) {
			prop.wakePhysics();
		}
	}

	private static int contactFace(OrientedBox part, Vec3 normal) {
		double alongX = normal.dot(part.axisX());
		double alongY = normal.dot(part.axisY());
		double alongZ = normal.dot(part.axisZ());
		if (Math.abs(alongX) >= Math.max(Math.abs(alongY), Math.abs(alongZ))) {
			return alongX < 0.0 ? 0 : 1;
		}
		if (Math.abs(alongY) >= Math.abs(alongZ)) {
			return alongY < 0.0 ? 2 : 3;
		}
		return alongZ < 0.0 ? 4 : 5;
	}

	// 绳索只提供拉力，松弛或两端都固定时无需投影。
	static double ropePull(double stretch, double inverseMass, double multiplier, boolean rigid, double dt) {
		if (stretch <= 0 || inverseMass <= 0) {
			return 0;
		}

		double compliance = rigid ? 0.0 : ROPE_COMPLIANCE / (dt * dt);
		return Math.max(0.0, stretch - compliance * multiplier) / (inverseMass + compliance);
	}

	private static double effectiveMass(Body first, Vec3 firstArm, @Nullable Body second, Vec3 secondArm, Vec3 axis) {
		return first.inverseEffectiveMass(firstArm, axis)
				+ (second == null ? 0.0 : second.inverseEffectiveMass(secondArm, axis));
	}

	private static Vec3 limit(Vec3 vector, double maximum) {
		double length = vector.length();
		return length > maximum ? vector.scale(maximum / length) : vector;
	}

	private static Vec3 rotate(Quaternionf orientation, Vec3 vector) {
		Vector3f result = orientation.transform(new Vector3f((float) vector.x, (float) vector.y, (float) vector.z));
		return new Vec3(result.x, result.y, result.z);
	}

	private static void turn(Quaternionf orientation, Vec3 radians) {
		double angle = radians.length();
		if (angle > EPSILON) {
			Quaternionf delta = new Quaternionf().rotationAxis((float) angle,
					(float) (radians.x / angle), (float) (radians.y / angle), (float) (radians.z / angle));
			orientation.premul(delta).normalize();
		}
	}

	private record Projection(int active, double error) {
	}

	private static class SupportEdges {
		private final Body[] targets;
		private final int[] next;
		private int size;

		private SupportEdges(int capacity) {
			targets = new Body[capacity];
			next = new int[capacity];
		}

		private void add(Body source, Body dependent) {
			targets[size] = dependent;
			next[size] = source.firstSupport;
			source.firstSupport = size++;
		}
	}

	private static class Body {
		private final PhysicsPropEntity prop;

		private final @Nullable MotionSample previous;

		private final boolean continuous;
		private @Nullable ContactHistory saved;
		private final List<OrientedBox> blocks = new ArrayList<>();
		private final Map<PhysicsPropEntity, Double> sideContacts = new LinkedHashMap<>();
		private final Vec3 pivot;
		private final Vec3 localCenter;
		private final Vec3 acceleration;
		private final Vec3 torque;
		private final PhysicsMaterial material;
		private final Vec3 initialCenter;
		private final OrientedBox initialShell;
		private final Quaternionf initialInverse;
		private final Quaternionf rotation;

		private final Quaternionf inverseRotation = new Quaternionf();
		private final Vector3f inertiaResponse = new Vector3f();
		private final double inverseMass;
		private final Vec3 inverseInertia;
		private final Vec3 incomingVelocity;
		private final List<OrientedBox> initialParts;
		private Vec3 damping;
		private double angularDamping;
		private @Nullable Entity supportEntity;
		private Vec3 travel = Vec3.ZERO;
		private @Nullable Entity unsampledAnchor;
		private Body sleepParent = this;
		private int firstSupport = -1;
		private double ropeExcess;
		private boolean sleepCandidate;
		private boolean sleepReady = true;
		private boolean supported;
		private boolean blocked;
		private @Nullable Rope connection;
		private List<Entity> neighbors = List.of();
		private @Nullable AABB neighborhood;
		private Vec3 center;
		private Vec3 velocity;
		private Vec3 spin;
		private boolean grounded;
		private boolean horizontalContact;
		private boolean verticalContact;
		private double groundClosingSpeed;
		private double wallClosingSpeed;
		private @Nullable List<OrientedBox> cachedParts;
		private @Nullable OrientedBox cachedShell;

		private @Nullable AABB cachedSweep;

		private Body(PhysicsPropEntity prop) {
			this.prop = prop;
			pivot = new Vec3(0.0, EntityContactBoxes.pivotY(prop), 0.0);
			rotation = prop.copyPhysicsRotation(new Quaternionf());
			initialInverse = new Quaternionf(rotation).conjugate();
			inverseRotation.set(initialInverse);
			OrientedBox shape = EntityContactBoxes.at(prop);
			initialParts = shape.parts();
			initialShell = shape;
			cachedShell = initialShell;
			cachedParts = initialParts;
			material = prop.physicsMaterial();
			BodyMass mass = new BodyMass(shape, material);
			initialCenter = mass.center;
			localCenter = rotate(initialInverse, initialCenter.subtract(prop.position().add(pivot)));
			center = initialCenter;
			inverseMass = mass.inverseMass;
			inverseInertia = mass.inverseInertia;
			double gravity = prop.isNoGravity() ? 0 : prop.ropeGravity();
			acceleration = prop.takeForce().scale(inverseMass).add(0, -gravity, 0);
			torque = prop.takeTorque();
			velocity = prop.getDeltaMovement();
			incomingVelocity = velocity;
			spin = spinOf(prop);
			MotionSample sample = LAST_MOTION.get(prop);
			previous = sample != null && sample.tick == prop.level().getGameTime() - 1 ? sample : null;
			continuous = previous != null && previous.matches(this);
		}

		private Vec3 position() {
			return center.subtract(rotate(rotation, localCenter)).subtract(pivot);
		}

		private void setDamping(double dt) {
			boolean tethered = prop.usesRopeSolver();
			double drag = Math.pow(tethered ? 0.95 : prop.getAirDrag(), dt);
			damping = new Vec3(drag, tethered ? drag : 1.0, drag);
			angularDamping = Math.pow(material.spinRetention(), dt);
		}

		private Body sleepRoot() {
			Body node = this;
			while (node.sleepParent != node) {
				node.sleepParent = node.sleepParent.sleepParent;
				node = node.sleepParent;
			}
			return node;
		}

		private void linkSleepComponent(Body other) {
			sleepRoot().sleepParent = other.sleepRoot();
		}

		private void predict(double dt) {
			grounded = false;
			supportEntity = null;
			velocity = limit(velocity.add(acceleration.scale(dt)), MAX_SPEED);
			if (torque != Vec3.ZERO) {
				spin = spin.add(applyInverseInertia(torque).scale(dt));
			}
			spin = limit(spin, MAX_SPIN);
			travel = velocity.scale(dt);
			center = center.add(travel);
			turn(rotation, spin.scale(dt));
			invalidateGeometry();
		}

		private Vec3 resolvedVelocity() {
			Vec3 result = limit(velocity, MAX_SPEED);
			if (connection == null || connection.broken) {
				return result;
			}
			// 受力关节的约束修正可能抵消整整一刻的位移。
			// 只消去未实际移动的那部分速度，避免把穿透修正量转成速度。
			double speedSquared = result.lengthSqr();
			if (speedSquared <= EPSILON * EPSILON) {
				return Vec3.ZERO;
			}
			// 即使发生侧向位置修正或反弹，也要消去继续拉伸绷紧关节的速度分量。
			double travelled = center.subtract(initialCenter).dot(result);
			double retained = net.minecraft.util.Mth.clamp(travelled / speedSquared, 0.0, 1.0);
			return result.scale(0.25 + 0.75 * retained);
		}

		private Vec3 localPoint(Vec3 point) {
			return rotate(initialInverse, point.subtract(initialCenter));
		}

		private Vec3 applyInverseInertia(Vec3 torque) {
			Vector3f response = angularResponse(torque.x, torque.y, torque.z);
			return new Vec3(response.x, response.y, response.z);
		}

		// 返回刚体复用的旋转工作向量，调用方在下一次计算前取走分量。
		private Vector3f angularResponse(double x, double y, double z) {
			Vector3f response = inertiaResponse.set((float) x, (float) y, (float) z);
			inverseRotation.transform(response);
			response.set((float) (response.x * inverseInertia.x), (float) (response.y * inverseInertia.y),
					(float) (response.z * inverseInertia.z));
			return rotation.transform(response);
		}

		private double inverseEffectiveMass(Vec3 arm, Vec3 axis) {
			Vec3 lever = arm.cross(axis);
			Vector3f response = angularResponse(lever.x, lever.y, lever.z);
			return inverseMass + (lever.x * response.x + lever.y * response.y + lever.z * response.z);
		}

		private void project(Vec3 arm, Vec3 impulse) {
			Vec3 angle = limit(applyInverseInertia(arm.cross(impulse)), 0.22);
			center = center.add(impulse.scale(inverseMass));
			turn(rotation, angle);
			invalidateGeometry();
		}

		private void impulse(Vec3 arm, Vec3 impulse) {
			impulse(arm, impulse.x, impulse.y, impulse.z);
		}

		private void impulse(Vec3 arm, double x, double y, double z) {
			velocity = velocity.add(x * inverseMass, y * inverseMass, z * inverseMass);
			Vector3f response = angularResponse(arm.y * z - arm.z * y, arm.z * x - arm.x * z, arm.x * y - arm.y * x);
			spin = spin.add(response.x, response.y, response.z);
		}

		private Vec3 pointVelocity(Vec3 arm) {
			return velocity.add(spin.y * arm.z - spin.z * arm.y, spin.z * arm.x - spin.x * arm.z,
					spin.x * arm.y - spin.y * arm.x);
		}

		private void recordImpact(Vec3 normal, double closingSpeed) {
			if (Math.abs(normal.y) > 0.65) {
				verticalContact = true;
				if (normal.y > 0.65) {
					groundClosingSpeed = Math.max(groundClosingSpeed, closingSpeed);
				}
			} else {
				horizontalContact = true;
				wallClosingSpeed = Math.max(wallClosingSpeed, closingSpeed);
			}
		}

		private void refreshNeighborhood(ServerLevel level, Map<PhysicsPropEntity, Body> bodies) {
			AABB box = sweptBounds();
			if (neighborhood != null && neighborhood.contains(box.minX, box.minY, box.minZ)
					&& neighborhood.contains(box.maxX, box.maxY, box.maxZ)) {
				return;
			}
			neighborhood = box.inflate(0.35);
			blocks.clear();
			for (var shape : PhysicsWorld.blocks(level, prop, neighborhood)) {
				for (AABB part : shape.toAabbs()) {
					blocks.add(OrientedBox.fromAabb(part));
				}
			}
			//noinspection SuspiciousMethodCalls
			neighbors = PhysicsWorld.entities(level, prop, neighborhood.inflate(EntityContactBoxes.BROAD_PHASE_MARGIN),
					entity -> entity.isAlive() && !bodies.containsKey(entity)
							&& (entity instanceof PhysicsPropEntity other
							? other.participatesInObbContact() && !(other.usesRopeSolver() && other.ropeMovable())
							: EntityMovementContacts.yieldsToOrdinaryEntities(prop)
							? EntityMovementContacts.canCollide(prop, entity) : PhysicsEntities.collidable(entity, prop)));
		}

		private void reportImpact() {
			sideContacts.forEach((other, speed) -> {
				prop.notifyRopePropContact(other, incomingVelocity, speed);
				other.notifyRopePropContact(prop, other.getDeltaMovement(), speed);
			});
			prop.finishRopeContactTick(incomingVelocity, horizontalContact, verticalContact,
					groundClosingSpeed, wallClosingSpeed);
		}

		private List<OrientedBox> parts() {
			if (cachedParts != null) {
				return cachedParts;
			}

			OrientedBox outer = shell();
			if (!(prop instanceof FlyingBasinEntity)) {
				cachedParts = outer.parts();
				return cachedParts;
			}

			// 盆底、盆壁和边沿共用外壳的三个轴，只有中心偏移不同。
			Quaternionf delta = new Quaternionf(rotation).mul(initialInverse);
			List<OrientedBox> transformed = new ArrayList<>(initialParts.size());
			for (OrientedBox part : initialParts) {
				Vec3 offset = rotate(delta, part.center().subtract(initialCenter));
				transformed.add(new OrientedBox(center.add(offset), part.halfExtents(),
						outer.axisX(), outer.axisY(), outer.axisZ()));
			}
			cachedParts = transformed;
			return transformed;
		}

		private OrientedBox shell() {
			if (cachedShell == null) {
				Quaternionf delta = new Quaternionf(rotation).mul(initialInverse);
				Vec3 offset = rotate(delta, initialShell.center().subtract(initialCenter));
				cachedShell = new OrientedBox(center.add(offset), initialShell.halfExtents(),
						rotate(delta, initialShell.axisX()), rotate(delta, initialShell.axisY()), rotate(delta, initialShell.axisZ()));
			}
			return cachedShell;
		}

		private AABB bounds() {
			return shell().bounds();
		}

		private AABB sweptBounds() {
			if (travel == Vec3.ZERO) {
				return bounds();
			}

			if (cachedSweep == null) {
				cachedSweep = bounds().expandTowards(-travel.x, -travel.y, -travel.z);
			}
			return cachedSweep;
		}

		private void invalidateGeometry() {
			inverseRotation.set(rotation).conjugate();
			cachedSweep = null;
			cachedShell = null;
			cachedParts = null;
		}
	}

	private record MotionSample(long tick, Vec3 position, Quaternionf rotation, Vec3 velocity, Vec3 spin,
								@Nullable ContactHistory contacts) {
		private boolean matches(Body body) {
			return position.equals(body.prop.position()) && rotation.equals(body.rotation)
					&& velocity.equals(body.velocity) && spin.equals(body.spin);
		}
	}

	private static class Rope {
		private final Body child;
		@Nullable
		private final Body parent;
		private final Vec3 childPoint;
		private final Vec3 anchorPoint;
		private final Vec3 previousAnchorPoint;
		private final double breakLength;
		private final double constraintLength;
		private final boolean rigid;
		private double multiplier;
		private boolean broken;

		private Vec3 childArm;
		private Vec3 parentArm;
		private Vec3 axis;
		private Vec3 anchorVelocity;
		private double axisMass;

		private Rope(Body child, @Nullable Body parent, Vec3 anchorPoint, @Nullable Vec3 previousAnchorPoint) {
			this.child = child;
			this.parent = parent;
			this.childPoint = child.localPoint(child.prop.ropeChildPoint());
			this.anchorPoint = parent == null ? anchorPoint : parent.localPoint(anchorPoint);
			this.previousAnchorPoint = previousAnchorPoint == null ? anchorPoint : previousAnchorPoint;
			constraintLength = child.prop.ropeConstraintLength();
			rigid = child.prop.ropeIsRigid();
			breakLength = Math.max(ROPE_LENGTH + EPSILON, child.prop.ropeBreakLength());
		}

		private Vec3 anchorPosition(Vec3 parentArm, double progress) {
			return parent == null ? previousAnchorPoint.lerp(anchorPoint, progress) : parent.center.add(parentArm);
		}

		private void testExternalImpulse() {
			if (rigid) {
				return;
			}
			Vec3 parentArm = parent == null ? Vec3.ZERO : rotate(parent.rotation, anchorPoint);
			Vec3 delta = child.center.add(rotate(child.rotation, childPoint)).subtract(anchorPosition(parentArm, 0.0));
			Vec3 displacement = externalPointDisplacement(child, childPoint);
			if (parent != null) {
				displacement = displacement.subtract(externalPointDisplacement(parent, anchorPoint));
			}
			double projected = delta.add(displacement).length();
			if (projected > breakLength && projected > delta.length() + EPSILON) {
				detach();
			}
		}

		private void testBreak(double progress) {
			if (broken || rigid) {
				return;
			}
			Vec3 childArm = rotate(child.rotation, childPoint);
			Vec3 parentArm = parent == null ? Vec3.ZERO : rotate(parent.rotation, anchorPoint);
			double distance = child.center.add(childArm).distanceTo(anchorPosition(parentArm, progress));
			if (distance > breakLength) {
				detach();
			}
		}

		private double project(double progress, double dt) {
			if (broken) {
				return 0.0;
			}
			Vec3 childArm = rotate(child.rotation, childPoint);
			Vec3 parentArm = parent == null ? Vec3.ZERO : rotate(parent.rotation, anchorPoint);
			Vec3 delta = child.center.add(childArm).subtract(anchorPosition(parentArm, progress));
			double distance = delta.length();
			if (distance <= constraintLength + EPSILON) {
				return 0.0;
			}
			double stretch = distance - constraintLength;
			Vec3 normal = delta.scale(1.0 / distance);
			double inverseMass = effectiveMass(child, childArm, parent, parentArm, normal);
			double pull = ropePull(stretch, inverseMass, multiplier, rigid, dt);
			if (pull <= 0.0) {
				return stretch;
			}
			multiplier += pull;
			child.project(childArm, normal.scale(-pull));
			if (parent != null) {
				parent.project(parentArm, normal.scale(pull));
			}
			return stretch;
		}

		private void detach() {
			broken = true;
			child.prop.detachGlue();
		}

		// 速度迭代只改线速度和角速度。每个子步的位置投影结束后重建一次关节几何。
		private boolean prepareVelocity(double progress) {
			if (broken) {
				return false;
			}

			childArm = rotate(child.rotation, childPoint);
			parentArm = parent == null ? Vec3.ZERO : rotate(parent.rotation, anchorPoint);
			Vec3 delta = child.center.add(childArm).subtract(anchorPosition(parentArm, progress));
			double distance = delta.length();
			if (distance < EPSILON || (distance < constraintLength - EPSILON && multiplier == 0.0)) {
				return false;
			}

			axis = delta.scale(1.0 / distance);
			axisMass = effectiveMass(child, childArm, parent, parentArm, axis);
			if (parent == null) {
				anchorVelocity = anchorPoint.subtract(previousAnchorPoint);
			}
			return true;
		}

		private void solveVelocity() {
			Vec3 anchor = parent == null ? anchorVelocity : parent.pointVelocity(parentArm);
			double separatingSpeed = child.pointVelocity(childArm).subtract(anchor).dot(axis);
			if (separatingSpeed <= EPSILON) {
				return;
			}

			Vec3 impulse = axis.scale(separatingSpeed / axisMass);
			child.impulse(childArm, impulse.scale(-1.0));
			if (parent != null) {
				parent.impulse(parentArm, impulse);
			}
		}
	}

	private static class ContactGrid {
		private final List<Body> bodies;
		private final boolean[] enabled;
		private final CellRange[] ranges;

		private CellRange pending = new CellRange();
		private final Long2ObjectOpenHashMap<IntArrayList> cells = new Long2ObjectOpenHashMap<>();
		private final ArrayDeque<IntArrayList> spareBuckets = new ArrayDeque<>();
		private final BitSet candidates = new BitSet();

		private ContactGrid(List<Body> bodies) {
			this.bodies = bodies;
			enabled = new boolean[bodies.size()];
			ranges = new CellRange[bodies.size()];
			for (int index = 0; index < bodies.size(); index++) {
				enabled[index] = bodies.get(index).prop.participatesInObbContact();
				if (enabled[index]) {
					ranges[index] = new CellRange();
				}
			}
		}

		private boolean refresh(int index) {
			CellRange current = ranges[index];
			AABB bounds = bodies.get(index).sweptBounds();
			if (current.indexedBounds == bounds) {
				return false;
			}

			pending.set(bounds);
			if (current.sameCells(pending)) {
				current.indexedBounds = bounds;
				return false;
			}

			// 只访问移出和移入的格子，交换缓冲区以复用旧范围。
			updateCells(index, current, pending, false);
			updateCells(index, pending, current, true);
			ranges[index] = pending;
			pending = current;
			return true;
		}

		private void updateCells(int index, CellRange region, CellRange excluded, boolean adding) {
			for (int x = region.minX; x <= region.maxX; x++) {
				for (int y = region.minY; y <= region.maxY; y++) {
					for (int z = region.minZ; z <= region.maxZ; z++) {
						updateBucket(index, x, y, z, excluded, adding);
					}
				}
			}
		}

		private void updateBucket(int index, int x, int y, int z, CellRange excluded, boolean adding) {
			if (excluded.contains(x, y, z)) {
				return;
			}

			long key = BlockPos.asLong(x, y, z);
			IntArrayList bucket = cells.get(key);
			if (adding) {
				if (bucket == null) {
					bucket = spareBuckets.isEmpty() ? new IntArrayList() : spareBuckets.removeLast();
					cells.put(key, bucket);
				}
				bucket.add(index);
				return;
			}

			bucket.rem(index);
			if (bucket.isEmpty()) {
				cells.remove(key);
				spareBuckets.addLast(bucket);
			}
		}

		private BitSet candidates(int index) {
			candidates.clear();
			CellRange range = ranges[index];
			for (int cellX = range.minX; cellX <= range.maxX; cellX++) {
				for (int cellY = range.minY; cellY <= range.maxY; cellY++) {
					for (int cellZ = range.minZ; cellZ <= range.maxZ; cellZ++) {
						IntArrayList bucket = cells.get(BlockPos.asLong(cellX, cellY, cellZ));
						collectLaterContacts(bucket, index);
					}
				}
			}
			return candidates;
		}

		private void collectLaterContacts(IntArrayList bucket, int index) {
			for (int entry = 0; entry < bucket.size(); entry++) {
				int otherIndex = bucket.getInt(entry);
				if (otherIndex > index) {
					candidates.set(otherIndex);
				}
			}
		}
	}

	private static class CellRange {
		private @Nullable AABB indexedBounds;
		private int minX = 1;
		private int minY = 1;
		private int minZ = 1;
		private int maxX;
		private int maxY;
		private int maxZ;

		private void set(AABB bounds) {
			indexedBounds = bounds;
			minX = Mth.floor(bounds.minX);
			minY = Mth.floor(bounds.minY);
			minZ = Mth.floor(bounds.minZ);
			maxX = Mth.floor(bounds.maxX);
			maxY = Mth.floor(bounds.maxY);
			maxZ = Mth.floor(bounds.maxZ);
		}

		private boolean sameCells(CellRange other) {
			return minX == other.minX && minY == other.minY && minZ == other.minZ
					&& maxX == other.maxX && maxY == other.maxY && maxZ == other.maxZ;
		}

		private boolean contains(int x, int y, int z) {
			return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
		}
	}

	// 历史只保存值数据，不能通过弱键的值把实体、世界或上一轮 Body 留住。
	private static class ContactHistory {
		private static final int MAX_POINTS = 32;
		private static final double RETENTION = 0.75;
		private final List<SavedPoint> points = new ArrayList<>();
		private int substeps;

		private void reset(int steps) {
			points.clear();
			substeps = steps;
		}

		private void save(Contact contact) {
			if (points.size() == MAX_POINTS) {
				return;
			}

			ContactKey key = contact.feature;
			points.add(new SavedPoint(contact.collider(), key.ownPart, key.targetPart, key.faces,
					contact.firstLocalArm, contact.secondLocalArm, contact.normal, contact.load,
					contact.friction.x, contact.friction.y, contact.friction.z));
		}

		private void restore(Contact contact, int steps) {
			int nearest = -1;
			double best = Double.POSITIVE_INFINITY;
			Object collider = contact.collider();
			for (int i = 0; i < points.size(); i++) {
				SavedPoint saved = points.get(i);
				if (!saved.matches(contact, collider)) {
					continue;
				}

				double distance = saved.firstArm.distanceToSqr(contact.firstLocalArm)
						+ saved.secondArm.distanceToSqr(contact.secondLocalArm);
				if (distance < best) {
					nearest = i;
					best = distance;
				}
			}
			if (nearest < 0) {
				return;
			}

			// 一份支撑冲量只能交给一个新接触点。步长改变时按 dt 比例缩放。
			SavedPoint saved = points.remove(nearest);
			contact.seed(saved, RETENTION * substeps / steps);
		}
	}

	private record SavedPoint(Object collider, int ownPart, int targetPart, int faces,
							  Vec3 firstArm, Vec3 secondArm, Vec3 normal, double load,
							  double frictionX, double frictionY, double frictionZ) {
		private boolean matches(Contact contact, Object target) {
			ContactKey key = contact.feature;
			if (ownPart != key.ownPart || targetPart != key.targetPart || faces != key.faces) {
				return false;
			}
			if (!collider.equals(target) || normal.dot(contact.normal) < ContactSet.MIN_NORMAL_DOT) {
				return false;
			}

			return firstArm.distanceToSqr(contact.firstLocalArm) <= ContactSet.POINT_TOLERANCE_SQUARED
					&& secondArm.distanceToSqr(contact.secondLocalArm) <= ContactSet.POINT_TOLERANCE_SQUARED;
		}
	}

	private static class ContactSet {
		private static final double POINT_TOLERANCE_SQUARED = 0.025 * 0.025;
		private static final double MIN_NORMAL_DOT = 0.98;
		private final Map<ContactKey, Contact> byFeature = new HashMap<>();
		private final List<Contact> ordered = new ArrayList<>();
		private ContactKey probe = new ContactKey();

		private final List<Vec3> patch = new ArrayList<>();
		private final List<Vec3> scratch = new ArrayList<>();

		private void clear() {
			byFeature.clear();
			ordered.clear();
		}

		private void warmStart(int substeps) {
			for (Contact contact : ordered) {
				if (!contact.persistent || !contact.first.continuous) {
					continue;
				}
				if (contact.second != null && !contact.second.continuous) {
					continue;
				}

				ContactHistory history = contact.first.previous.contacts;
				if (history != null) {
					history.restore(contact, substeps);
				}
			}
		}

		private void saveHistory(int substeps) {
			for (Contact contact : ordered) {
				if (!contact.persistent || contact.load <= EPSILON) {
					continue;
				}

				Body owner = contact.first;
				if (owner.saved == null) {
					ContactHistory previous = owner.previous == null ? null : owner.previous.contacts;
					owner.saved = previous == null ? new ContactHistory() : previous;
					owner.saved.reset(substeps);
				}
				owner.saved.save(contact);
			}
		}

		private Vec3 addPatch(Body first, @Nullable Body second, @Nullable Entity external, Object target,
							  OrientedBox own, OrientedBox obstacle, int ownIndex, int targetIndex, Vec3 normal) {
			ContactManifold.collect(own, obstacle, normal, patch, scratch);
			Vec3 centroid = ContactManifold.centroid(patch);
			int faces = contactFace(own, normal) * 6 + contactFace(obstacle, normal.scale(-1.0));
			probe.set(first, target, ownIndex, targetIndex, faces);
			// 先求合力，避免物体居中平落时产生额外的角冲量。
			Contact previous = byFeature.get(probe);
			Contact head = addPoint(previous, first, second, external, centroid, normal);
			if (patch.size() > 1) {
				for (int i = 0; i < patch.size(); i++) {
					head = addPoint(head, first, second, external, patch.get(i), normal);
				}
			}
			if (previous == null) {
				byFeature.put(probe, head);
				probe = new ContactKey();
			} else {
				if (previous != head) {
					byFeature.replace(probe, head);
				}
			}
			return centroid;
		}

		private Contact addPoint(@Nullable Contact head, Body first, @Nullable Body second, @Nullable Entity external,
								 Vec3 targetPoint, Vec3 normal) {
			Vec3 firstLocal = rotate(first.inverseRotation, targetPoint.subtract(first.center));
			Vec3 secondLocal = second == null ? targetPoint : rotate(second.inverseRotation, targetPoint.subtract(second.center));
			for (Contact contact = head; contact != null; contact = contact.nextFeature) {
				if (contact.referenceFirst.distanceToSqr(firstLocal) <= POINT_TOLERANCE_SQUARED
						&& contact.referenceSecond.distanceToSqr(secondLocal) <= POINT_TOLERANCE_SQUARED
						&& contact.referenceNormal.dot(normal) >= MIN_NORMAL_DOT) {
					contact.update(firstLocal, secondLocal, targetPoint, normal);
					return head;
				}
			}
			Contact contact = new Contact(head == null ? probe : head.feature, second, external, firstLocal, secondLocal, normal, head);
			contact.update(firstLocal, secondLocal, targetPoint, normal);
			ordered.add(contact);
			return contact;
		}
	}

	private static class ContactKey {
		private Body first;
		private Object target;
		private int ownPart;
		private int targetPart;
		private int faces;

		private void set(Body first, Object target, int ownPart, int targetPart, int faces) {
			this.first = first;
			this.target = target;
			this.ownPart = ownPart;
			this.targetPart = targetPart;
			this.faces = faces;
		}

		@Override
		public int hashCode() {
			int hash = 31 * System.identityHashCode(first) + target.hashCode();
			hash = 31 * hash + ownPart;
			hash = 31 * hash + targetPart;
			return 31 * hash + faces;
		}

		@Override
		public boolean equals(Object object) {
			return object instanceof ContactKey key && first == key.first && target.equals(key.target)
					&& ownPart == key.ownPart && targetPart == key.targetPart && faces == key.faces;
		}
	}

	private static class Contact {
		private final ContactKey feature;
		private boolean persistent;

		private final Body first;
		@Nullable
		private final Body second;
		@Nullable
		private final Entity external;
		@Nullable
		private final Contact nextFeature;
		private final Vec3 referenceFirst;
		private final Vec3 referenceSecond;
		private final Vec3 referenceNormal;
		private Vec3 firstLocalArm;
		private Vec3 secondLocalArm;
		private Vec3 targetPoint;
		private Vec3 normal;
		private Vec3 firstArm;
		private Vec3 secondArm;
		private Vec3 externalVelocity;
		private double normalMass;
		private double staticFriction;
		private double dynamicFriction;
		private double rebound;
		private double load;
		private final Vector3d friction = new Vector3d();

		private Contact(ContactKey feature, @Nullable Body second, @Nullable Entity external,
		                Vec3 firstLocal, Vec3 secondLocal, Vec3 normal, @Nullable Contact nextFeature) {
			this.feature = feature;
			this.first = feature.first;
			this.second = second;
			this.external = external;
			this.referenceFirst = firstLocal;
			this.referenceSecond = secondLocal;
			this.referenceNormal = normal;
			this.nextFeature = nextFeature;
		}

		private void update(Vec3 firstLocal, Vec3 secondLocal, Vec3 targetPoint, Vec3 normal) {
			this.firstLocalArm = firstLocal;
			this.secondLocalArm = secondLocal;
			this.targetPoint = targetPoint;
			this.normal = normal;
		}

		private void prepare() {
			firstArm = rotate(first.rotation, firstLocalArm);
			secondArm = second == null ? Vec3.ZERO : rotate(second.rotation, secondLocalArm);
			externalVelocity = external == null ? Vec3.ZERO : PhysicsPropEntity.contactVelocity(external);
			if (external instanceof PhysicsPropEntity prop) {
				externalVelocity = prop.velocityAt(targetPoint);
			}
			normalMass = 1.0 / effectiveMass(first, firstArm, second, secondArm, normal);
			// 关节已经约束连接点，相邻链节仍需能够转动和滑动。
			boolean adjacent = second != null && (first.prop.isGluedTo(second.prop) || second.prop.isGluedTo(first.prop));
			double scale = adjacent ? 0.12 : 1.0;
			PhysicsMaterial surface = second == null ? PhysicsMaterial.DEFAULT : second.material;
			staticFriction = scale * Math.sqrt(first.material.staticFriction() * surface.staticFriction());
			dynamicFriction = scale * Math.sqrt(first.material.dynamicFriction() * surface.dynamicFriction());
			double closing = -relativeVelocity().dot(normal);
			persistent = external == null && closing >= -EPSILON && closing <= PhysicsPropEntity.SETTLE_SPEED_Y;
			if (closing <= EPSILON) {
				return;
			}
			PhysicsPropEntity other = second == null ? null : second.prop;
			if (external instanceof PhysicsPropEntity prop) {
				other = prop;
			}
			if (other != null && Math.abs(normal.y) <= 0.5) {
				first.sideContacts.merge(other, closing, Math::max);
			}
			first.recordImpact(normal, closing);
			if (second != null) {
				second.recordImpact(normal.scale(-1), closing);
			}
			if (!adjacent && closing > PhysicsPropEntity.SETTLE_SPEED_Y && (external == null || other != null)) {
				double elasticity = first.prop.getBounceRestitution();
				if (other != null) {
					elasticity = Math.sqrt(elasticity * other.getBounceRestitution());
				}
				rebound = elasticity * closing;
			}
		}

		private Vec3 relativeVelocity() {
			return first.pointVelocity(firstArm).subtract(second == null ? externalVelocity : second.pointVelocity(secondArm));
		}

		private Object collider() {
			return second == null ? feature.target : second.prop.getUUID();
		}

		private void seed(SavedPoint saved, double scale) {
			double support = Math.min(saved.load * scale, normalMass * PhysicsPropEntity.SETTLE_SPEED_Y);
			double ratio = support / saved.load;
			// 法线可能轻微变化，只保留新切平面内的摩擦，并按当前材质限制静摩擦。
			double along = normal.x * saved.frictionX + normal.y * saved.frictionY + normal.z * saved.frictionZ;
			double x = (saved.frictionX - normal.x * along) * ratio;
			double y = (saved.frictionY - normal.y * along) * ratio;
			double z = (saved.frictionZ - normal.z * along) * ratio;
			double maximum = staticFriction * support;
			double squared = x * x + y * y + z * z;
			if (squared > maximum * maximum) {
				double factor = maximum / Math.sqrt(squared);
				x *= factor;
				y *= factor;
				z *= factor;
			}
			if (applyPair(normal.x * support + x, normal.y * support + y, normal.z * support + z)) {
				load = support;
				friction.set(x, y, z);
			}
		}

		private void applyImpulse() {
			// 法向支撑减小时也要撤回累积冲量，再按新载荷重新限制摩擦。
			Vec3 relative = relativeVelocity();
			double previous = load;
			load = Math.max(0, previous + (rebound - relative.dot(normal)) * normalMass);
			if (load == 0 && previous == 0) {
				return;
			}

			double delta = load - previous;
			if (delta != 0 && applyPair(normal.x * delta, normal.y * delta, normal.z * delta)) {
				relative = relativeVelocity();
			}
			applyFriction(relative);
		}

		private void applyFriction(Vec3 relative) {
			double normalSpeed = relative.dot(normal);
			double x = relative.x - normal.x * normalSpeed;
			double y = relative.y - normal.y * normalSpeed;
			double z = relative.z - normal.z * normalSpeed;
			double speed = Math.sqrt(x * x + y * y + z * z);
			double oldX = friction.x, oldY = friction.y, oldZ = friction.z;
			if (speed > EPSILON) {
				double inverseSpeed = 1.0 / speed;
				Vec3 axis = new Vec3(x * inverseSpeed, y * inverseSpeed, z * inverseSpeed);
				double mass = 1.0 / effectiveMass(first, firstArm, second, secondArm, axis);
				friction.sub(x * mass, y * mass, z * mass);
			}

			// 切向速度即使已经趋零，法向载荷下降仍可能让原静摩擦超出上限。
			double maxStatic = staticFriction * load;
			double squared = friction.x * friction.x + friction.y * friction.y + friction.z * friction.z;
			if (squared > maxStatic * maxStatic) {
				double length = Math.sqrt(squared);
				double maxDynamic = dynamicFriction * load;
				if (length > maxDynamic) {
					friction.mul(maxDynamic / length);
				}
			}
			applyPair(friction.x - oldX, friction.y - oldY, friction.z - oldZ);
		}

		private boolean applyPair(double x, double y, double z) {
			if (x * x + y * y + z * z < 1.0E-24) {
				return false;
			}

			first.impulse(firstArm, x, y, z);
			if (second != null) {
				second.impulse(secondArm, -x, -y, -z);
			}
			return true;
		}
	}
}
