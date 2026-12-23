package top.ctnstudio.yearecho.common.entity.physics;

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
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.physics.PhysicsMaterial;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.events.EntityGlueTickEvents;
import top.ctnstudio.yearecho.util.collision.ContactManifold;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.util.collision.OrientedBox;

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
		long tick = level.getGameTime();
		Map<Body, List<Rope>> children = new LinkedHashMap<>();
		for (Body child : bodies.values()) {
			Vec3 anchorPoint = child.prop.ropeFixedPoint();
			Body parent = null;
			Vec3 previousAnchorPoint = anchorPoint;
			if (child.prop.ropeAnchorId() != null) {
				Entity anchor = child.prop.isPhysicsSleeping()
						? level.getEntity(child.prop.ropeAnchorId()) : child.prop.resolveRopeAnchor(level);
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
					rope.testExternalImpulse(tick);
				}
				child.connection = rope;
				if (parent != null) {
					children.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(rope);
				}
				ropes.add(rope);
			}
		}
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
		for (int substep = 0; substep < substeps; substep++) {
			for (Body body : dynamic) {
				if (!body.prop.isPhysicsSleeping()) {
					body.predict(dt);
				}
			}
			double progress = (substep + 1) * dt;
			for (Rope rope : ropes) {
				rope.multiplier = 0.0;
				if (!rope.child.prop.isPhysicsSleeping()) {
					rope.testBreak(progress);
				}
			}
			contacts.clear();
			int positionIterations = ITERATIONS;
			for (int iteration = 0; iteration < positionIterations; iteration++) {
				solveContacts(level, dynamic, bodies, grid, contacts);
				if (iteration == 0) {
					for (Body body : dynamic) {
						body.travel = Vec3.ZERO;
					}
				}
				double error = 0.0;
				int activeRopes = 0;
				for (int index = 0; index < ropes.size(); index++) {
					Rope rope = ropes.get((iteration & 1) == 0 ? index : ropes.size() - index - 1);
					if (rope.child.prop.isPhysicsSleeping()) {
						continue;
					}
					activeRopes++;
					error = Math.max(error, rope.project(progress, dt));
				}
				positionIterations = Math.min(32, Math.max(ITERATIONS, activeRopes * 3));
				if (iteration + 1 >= ITERATIONS && error < 0.001) {
					break;
				}
			}
			// 相邻接触点的位置修正可能再次拉动本轮已处理的关节。
			// 求解速度前，沿链条正反两个方向释放剩余张力。
			for (int pass = 0; pass < ropes.size() * 2 && pass < 32; pass++) {
				double residual = 0;
				for (int index = 0; index < ropes.size(); index++) {
					Rope rope = ropes.get((pass & 1) == 0 ? index : ropes.size() - 1 - index);
					if (!rope.child.prop.isPhysicsSleeping()) {
						residual = Math.max(residual, rope.project(progress, dt));
					}
				}
				if (residual < 0.001) {
					break;
				}
			}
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
			int velocityIterations = Math.max(12, positionIterations);
			for (int iteration = 0; iteration < velocityIterations; iteration++) {
				for (int index = 0; index < ropes.size(); index++) {
					Rope rope = ropes.get((iteration & 1) == 0 ? ropes.size() - index - 1 : index);
					if (!rope.child.prop.isPhysicsSleeping()) {
						rope.solveVelocity(progress);
					}
				}
				for (int index = 0; index < contacts.ordered.size(); index++) {
					contacts.ordered.get(index).applyImpulse();
				}
			}
		}
		return contacts;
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
			sampleMotion(level, body.prop);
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

	private static void sampleMotion(ServerLevel level, PhysicsPropEntity prop) {
		LAST_MOTION.put(prop, new MotionSample(level.getGameTime(), prop.getDeltaMovement(), spinOf(prop)));
	}

	public static void forgetMotion(PhysicsPropEntity prop) {
		LAST_MOTION.remove(prop);
	}

	private static void sleepConnectedBodies(ServerLevel level, List<Body> bodies, List<Rope> ropes, ContactSet contacts) {
		SupportEdges supports = new SupportEdges(ropes.size() + contacts.ordered.size());
		for (Body body : bodies) {
			body.sleepCandidate = !body.prop.isPhysicsSleeping();
		}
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
				} else {
					if (rope.multiplier > 0.0 && lift.y < -EPSILON) {
						supports.add(child, parent);
					}
				}
			} else {
				if (rope.parent == null && rope.anchorPoint.distanceToSqr(rope.previousAnchorPoint) <= EPSILON * EPSILON) {
					child.supported |= bearing;
				} else {
					child.blocked = true;
				}
			}
		}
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
				} else {
					if (contact.normal.y < -0.65) {
						supports.add(first, second);
					}
				}
			} else {
				if (contact.external == null && contact.second == null) {
					first.supported |= contact.normal.y > 0.65;
				} else {
					first.blocked = true;
				}
			}
		}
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
			EntityGlueTickEvents.sleepGroup(level, members);
		}
	}

	private static Vec3 spinOf(PhysicsPropEntity prop) {
		return new Vec3(prop.getAngVelX(), prop.getAngVelY(), prop.getAngVelZ()).scale(Math.PI / 180.0);
	}

	private static Vec3 externalPointDisplacement(Body body, Vec3 localPoint, long tick) {
		MotionSample sample = LAST_MOTION.get(body.prop);
		Vec3 velocity = body.velocity;
		Vec3 spin = body.spin;
		if (sample != null && sample.tick == tick - 1) {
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
		Vec3 relative = other == null ? body.travel : body.travel.subtract(other.travel);
		List<OrientedBox> parts = body.parts();
		for (int partIndex = 0; partIndex < parts.size(); partIndex++) {
			OrientedBox part = parts.get(partIndex);
			AABB partBounds = part.bounds().expandTowards(relative.scale(-1));
			for (int index = 0; index < targets.size(); index++) {
				OrientedBox target = targets.get(index);
				if (!partBounds.intersects(target.bounds())) {
					continue;
				}
				Vec3 overlap = part.minimumTranslationVector(target);
				// 在目标的参考系中做扫掠检测。高速物体在这一步结束时可能已经相互远离。
				if (relative.lengthSqr() > 1.0E-6 && (overlap == null || relative.dot(overlap) >= 0)) {
					var hit = part.move(relative.scale(-1)).firstImpact(target, relative);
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
		if (body.prop.isRemoved() || (other != null && other.prop.isRemoved())
				|| correction.lengthSqr() <= EPSILON * EPSILON
				|| (external instanceof PhysicsPropEntity prop
				&& (prop.hasTopSupport(body.prop) || body.prop.defersToFreeLanding(prop, correction)))) {
			return false;
		}
		double penetration = correction.length();
		Vec3 normal = correction.scale(1.0 / penetration);
		if (body.prop.isPhysicsSleeping()) {
			body.prop.wakePhysics();
		}
		if (other != null && other.prop.isPhysicsSleeping()) {
			other.prop.wakePhysics();
		}
		if (external instanceof PhysicsPropEntity prop && prop.isPhysicsSleeping()) {
			prop.wakePhysics();
		}
		if (normal.y > 0.99 && other == null && external == null && body.velocity.y < 0
				&& body.prop.onGroundContact(body.bounds().move(correction))) {
			return true;
		}
		Vec3 opposite = normal.scale(-1.0);
		List<Vec3> patch = ContactManifold.points(ownPart, targetPart, normal);
		int faces = contactFace(ownPart, normal) * 6 + contactFace(targetPart, opposite);
		Vec3 centroid = Vec3.ZERO;
		for (Vec3 point : patch) {
			centroid = centroid.add(point);
		}
		centroid = centroid.scale(1.0 / patch.size());
		// 先求合力，避免物体居中平落时产生额外的角冲量。
		contacts.add(body, other, external, targetKey, ownPartIndex, targetPartIndex, faces,
				centroid.subtract(body.center), other == null ? Vec3.ZERO : centroid.subtract(other.center), centroid, normal);
		if (patch.size() > 1) {
			for (Vec3 point : patch) {
				contacts.add(body, other, external, targetKey, ownPartIndex, targetPartIndex, faces,
						point.subtract(body.center), other == null ? Vec3.ZERO : point.subtract(other.center), point, normal);
			}
		}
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

		private Body(PhysicsPropEntity prop) {
			this.prop = prop;
			pivot = new Vec3(0.0, EntityContactBoxes.pivotY(prop), 0.0);
			rotation = new Quaternionf(EntityContactBoxes.rotation(prop, 1.0F));
			initialInverse = new Quaternionf(rotation).conjugate();
			OrientedBox shape = EntityContactBoxes.at(prop);
			initialParts = shape.parts();
			initialShell = prop instanceof FlyingBasinEntity basin ? EntityContactBoxes.basinShell(basin) : shape;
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
			spin = new Vec3(prop.getAngVelX(), prop.getAngVelY(), prop.getAngVelZ()).scale(Math.PI / 180.0);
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
			double retained = Math.clamp(travelled / speedSquared, 0.0, 1.0);
			return result.scale(0.25 + 0.75 * retained);
		}

		private Vec3 localPoint(Vec3 point) {
			return rotate(initialInverse, point.subtract(initialCenter));
		}

		private Vec3 applyInverseInertia(Vec3 torque) {
			Vec3 local = rotate(new Quaternionf(rotation).conjugate(), torque);
			return rotate(rotation, local.multiply(inverseInertia));
		}

		private double inverseEffectiveMass(Vec3 arm, Vec3 axis) {
			Vec3 lever = arm.cross(axis);
			return inverseMass + lever.dot(applyInverseInertia(lever));
		}

		private void project(Vec3 arm, Vec3 impulse) {
			Vec3 angle = limit(applyInverseInertia(arm.cross(impulse)), 0.22);
			center = center.add(impulse.scale(inverseMass));
			turn(rotation, angle);
			invalidateGeometry();
		}

		private void impulse(Vec3 arm, Vec3 impulse) {
			velocity = velocity.add(impulse.scale(inverseMass));
			spin = spin.add(applyInverseInertia(arm.cross(impulse)));
		}

		private Vec3 pointVelocity(Vec3 arm) {
			return velocity.add(spin.cross(arm));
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
			for (var shape : level.getBlockCollisions(prop, neighborhood)) {
				for (AABB part : shape.toAabbs()) {
					blocks.add(OrientedBox.fromAabb(part));
				}
			}
			//noinspection SuspiciousMethodCalls
			neighbors = level.getEntities(prop, neighborhood.inflate(EntityContactBoxes.BROAD_PHASE_MARGIN),
					entity -> entity.isAlive() && !bodies.containsKey(entity)
							&& (entity instanceof PhysicsPropEntity other
							? other.participatesInObbContact() && !(other.usesRopeSolver() && other.ropeMovable())
							: EntityMovementContacts.yieldsToOrdinaryEntities(prop)
							? EntityMovementContacts.canCollide(prop, entity) : entity.canBeCollidedWith()));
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
			if (!(prop instanceof FlyingBasinEntity)) {
				cachedParts = shell().parts();
				return cachedParts;
			}
			Quaternionf delta = new Quaternionf(rotation).mul(initialInverse);
			List<OrientedBox> transformed = new ArrayList<>(initialParts.size());
			for (OrientedBox part : initialParts) {
				transformed.add(transform(part, delta));
			}
			cachedParts = transformed;
			return transformed;
		}

		private OrientedBox transform(OrientedBox part, Quaternionf delta) {
			return new OrientedBox(center.add(rotate(delta, part.center().subtract(initialCenter))),
					part.halfExtents(), rotate(delta, part.axisX()), rotate(delta, part.axisY()), rotate(delta, part.axisZ()));
		}

		private OrientedBox shell() {
			if (cachedShell == null) {
				cachedShell = transform(initialShell, new Quaternionf(rotation).mul(initialInverse));
			}
			return cachedShell;
		}

		private AABB bounds() {
			return shell().bounds();
		}

		private AABB sweptBounds() {
			return travel == Vec3.ZERO ? bounds() : bounds().expandTowards(travel.scale(-1));
		}

		private void invalidateGeometry() {
			cachedShell = null;
			cachedParts = null;
		}
	}

	private record MotionSample(long tick, Vec3 velocity, Vec3 spin) {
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

		private void testExternalImpulse(long tick) {
			if (rigid) {
				return;
			}
			Vec3 parentArm = parent == null ? Vec3.ZERO : rotate(parent.rotation, anchorPoint);
			Vec3 delta = child.center.add(rotate(child.rotation, childPoint)).subtract(anchorPosition(parentArm, 0.0));
			Vec3 displacement = externalPointDisplacement(child, childPoint, tick);
			if (parent != null) {
				displacement = displacement.subtract(externalPointDisplacement(parent, anchorPoint, tick));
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
			Vec3 normal = delta.scale(1.0 / distance);
			double inverseMass = effectiveMass(child, childArm, parent, parentArm, normal);
			double compliance = rigid ? 0.0 : ROPE_COMPLIANCE / (dt * dt);
			double pull = Math.max(0.0, (distance - constraintLength - compliance * multiplier) / (inverseMass + compliance));
			multiplier += pull;
			child.project(childArm, normal.scale(-pull));
			if (parent != null) {
				parent.project(parentArm, normal.scale(pull));
			}
			return Math.max(0.0, distance - constraintLength);
		}

		private void detach() {
			broken = true;
			child.prop.detachGlue();
		}

		private void solveVelocity(double progress) {
			if (broken) {
				return;
			}
			Vec3 childArm = rotate(child.rotation, childPoint);
			Vec3 parentArm = parent == null ? Vec3.ZERO : rotate(parent.rotation, anchorPoint);
			Vec3 delta = child.center.add(childArm).subtract(anchorPosition(parentArm, progress));
			double distance = delta.length();
			if (distance < EPSILON || (distance < constraintLength - EPSILON && multiplier == 0.0)) {
				return;
			}
			Vec3 axis = delta.scale(1.0 / distance);
			Vec3 anchorVelocity = parent == null ? anchorPoint.subtract(previousAnchorPoint)
					: parent.pointVelocity(parentArm);
			double separatingSpeed = child.pointVelocity(childArm).subtract(anchorVelocity).dot(axis);
			if (separatingSpeed <= EPSILON) {
				return;
			}
			Vec3 impulse = axis.scale(separatingSpeed / effectiveMass(child, childArm, parent, parentArm, axis));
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
			CellRange range = ranges[index];
			AABB bounds = bodies.get(index).sweptBounds();
			int minX = Mth.floor(bounds.minX);
			int minY = Mth.floor(bounds.minY);
			int minZ = Mth.floor(bounds.minZ);
			int maxX = Mth.floor(bounds.maxX);
			int maxY = Mth.floor(bounds.maxY);
			int maxZ = Mth.floor(bounds.maxZ);
			if (range.minX == minX && range.minY == minY && range.minZ == minZ
					&& range.maxX == maxX && range.maxY == maxY && range.maxZ == maxZ) {
				return false;
			}
			for (int cellX = range.minX; cellX <= range.maxX; cellX++) {
				for (int cellY = range.minY; cellY <= range.maxY; cellY++) {
					for (int cellZ = range.minZ; cellZ <= range.maxZ; cellZ++) {
						if (cellX >= minX && cellX <= maxX && cellY >= minY && cellY <= maxY
								&& cellZ >= minZ && cellZ <= maxZ) {
							continue;
						}
						long key = BlockPos.asLong(cellX, cellY, cellZ);
						IntArrayList bucket = cells.get(key);
						bucket.rem(index);
						if (bucket.isEmpty()) {
							cells.remove(key);
							spareBuckets.addLast(bucket);
						}
					}
				}
			}
			for (int cellX = minX; cellX <= maxX; cellX++) {
				for (int cellY = minY; cellY <= maxY; cellY++) {
					for (int cellZ = minZ; cellZ <= maxZ; cellZ++) {
						if (cellX >= range.minX && cellX <= range.maxX && cellY >= range.minY && cellY <= range.maxY
								&& cellZ >= range.minZ && cellZ <= range.maxZ) {
							continue;
						}
						long key = BlockPos.asLong(cellX, cellY, cellZ);
						IntArrayList bucket = cells.get(key);
						if (bucket == null) {
							bucket = spareBuckets.isEmpty() ? new IntArrayList() : spareBuckets.removeLast();
							cells.put(key, bucket);
						}
						bucket.add(index);
					}
				}
			}
			range.minX = minX;
			range.minY = minY;
			range.minZ = minZ;
			range.maxX = maxX;
			range.maxY = maxY;
			range.maxZ = maxZ;
			return true;
		}

		private BitSet candidates(int index) {
			candidates.clear();
			CellRange range = ranges[index];
			for (int cellX = range.minX; cellX <= range.maxX; cellX++) {
				for (int cellY = range.minY; cellY <= range.maxY; cellY++) {
					for (int cellZ = range.minZ; cellZ <= range.maxZ; cellZ++) {
						IntArrayList bucket = cells.get(BlockPos.asLong(cellX, cellY, cellZ));
						for (int entry = 0; entry < bucket.size(); entry++) {
							int otherIndex = bucket.getInt(entry);
							if (otherIndex > index) {
								candidates.set(otherIndex);
							}
						}
					}
				}
			}
			return candidates;
		}
	}

	private static class CellRange {
		private int minX = 1;
		private int minY = 1;
		private int minZ = 1;
		private int maxX;
		private int maxY;
		private int maxZ;
	}

	private static class ContactSet {
		private static final double POINT_TOLERANCE_SQUARED = 0.025 * 0.025;
		private static final double MIN_NORMAL_DOT = 0.98;
		private final Map<ContactKey, Contact> byFeature = new HashMap<>();
		private final List<Contact> ordered = new ArrayList<>();
		private final ContactKey probe = new ContactKey();

		private void clear() {
			byFeature.clear();
			ordered.clear();
		}

		private void add(Body first, @Nullable Body second, @Nullable Entity external, Object target,
		                 int ownPart, int targetPart, int faces, Vec3 firstArm, Vec3 secondArm,
		                 Vec3 targetPoint, Vec3 normal) {
			probe.set(first, target, ownPart, targetPart, faces);
			Contact head = byFeature.get(probe);
			Vec3 firstLocal = rotate(new Quaternionf(first.rotation).conjugate(), firstArm);
			Vec3 secondLocal = second == null ? targetPoint
					: rotate(new Quaternionf(second.rotation).conjugate(), secondArm);
			for (Contact contact = head; contact != null; contact = contact.nextFeature) {
				if (contact.referenceFirst.distanceToSqr(firstLocal) <= POINT_TOLERANCE_SQUARED
						&& contact.referenceSecond.distanceToSqr(secondLocal) <= POINT_TOLERANCE_SQUARED
						&& contact.referenceNormal.dot(normal) >= MIN_NORMAL_DOT) {
					contact.update(firstLocal, secondLocal, targetPoint, normal);
					return;
				}
			}
			Contact contact = new Contact(first, second, external, firstLocal, secondLocal, normal, head);
			contact.update(firstLocal, secondLocal, targetPoint, normal);
			if (head == null) {
				ContactKey key = new ContactKey();
				key.set(first, target, ownPart, targetPart, faces);
				byFeature.put(key, contact);
			} else {
				byFeature.replace(probe, contact);
			}
			ordered.add(contact);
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
		private Vec3 friction = Vec3.ZERO;

		private Contact(Body first, @Nullable Body second, @Nullable Entity external,
		                Vec3 firstLocal, Vec3 secondLocal, Vec3 normal, @Nullable Contact nextFeature) {
			this.first = first;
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

		private void applyImpulse() {
			// 对累积冲量做投影，让后续迭代能撤回相邻接触点施加的过量冲量。
			double previous = load;
			load = Math.max(0, load + (rebound - relativeVelocity().dot(normal)) * normalMass);
			if (load == 0 && previous == 0) {
				return;
			}
			applyPair(normal.scale(load - previous));
			Vec3 relative = relativeVelocity();
			Vec3 tangent = relative.subtract(normal.scale(relative.dot(normal)));
			double speed = tangent.length();
			Vec3 candidate = friction;
			if (speed > EPSILON) {
				Vec3 axis = tangent.scale(1.0 / speed);
				candidate = candidate.subtract(tangent.scale(1.0 / effectiveMass(first, firstArm, second, secondArm, axis)));
			}
			double maxStatic = staticFriction * load;
			if (candidate.lengthSqr() > maxStatic * maxStatic) {
				candidate = limit(candidate, dynamicFriction * load);
			}
			applyPair(candidate.subtract(friction));
			friction = candidate;
		}

		private void applyPair(Vec3 impulse) {
			if (impulse.lengthSqr() < 1.0E-24) {
				return;
			}
			first.impulse(firstArm, impulse);
			if (second != null) {
				second.impulse(secondArm, impulse.scale(-1.0));
			}
		}
	}
}
