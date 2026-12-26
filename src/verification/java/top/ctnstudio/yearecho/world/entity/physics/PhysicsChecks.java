package top.ctnstudio.yearecho.world.entity.physics;

import net.minecraft.nbt.CompoundTag;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.api.physics.PhysicsTags;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedPhysics;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedPhysics.Section;
import top.ctnstudio.yearecho.world.entity.firework.ChainBodyPhysics;

public class PhysicsChecks {
	public static void run() {
		checkChainPhysics();
		checkBigRed();
		checkWallAndFloor();
		checkShell();
		checkRayOrigin();
		checkRope();
		checkRest();
		checkAnchor();
	}

	private static void checkWallAndFloor() {
		var floor = new AABB(0, -1, 0, 1, 0, 1).inflate(ChainBodyPhysics.NODE_RADIUS);
		var wall = new AABB(-1, 0, 0, 0, 1, 1).inflate(ChainBodyPhysics.NODE_RADIUS);
		for (var blocks : List.of(List.of(floor, wall), List.of(wall, floor))) {
			for (double x : new double[]{0.081, 0.091, 0.101, 0.16, 0.24}) {
				checkCorner(blocks, x, true);
				checkCorner(blocks, x, false);
			}
		}
	}

	private static void checkCorner(List<AABB> blocks, double x, boolean pinned) {
		Vec3 down = new Vec3(0, -1, 0);
		Vec3 anchor = new Vec3(x, 1.2, 0.5);
		var chain = new ChainBodyPhysics(anchor, down);
		for (int tick = 0; tick < 90; tick++) {
			Vec3 pos = anchor.add(0, -Math.min(tick * 0.01, 0.37), 0);
			chain.advance(pos, down, pinned, blocks);
			checkLinks(chain);
			for (int j = 1; j <= 6; j++) {
				Vec3 node = chain.node(j, 1);
				check(node.x >= ChainBodyPhysics.NODE_RADIUS - 1E-6 && node.y >= ChainBodyPhysics.NODE_RADIUS - 1E-6,
						"Chain crossed wall or floor at " + node);
			}
		}
	}

	private static void checkShell() {
		var floor = OrientedBox.fromAabb(new AABB(0, 0, 0, 1, 0.1, 1));
		var wall = OrientedBox.fromAabb(new AABB(0, 0.1, 0, 0.1, 1, 1));
		var shell = OrientedBox.fromAabb(new AABB(0, 0, 0, 1, 1, 1)).withParts(List.of(floor, wall));
		var body = OrientedBox.fromAabb(new AABB(0.04, 0.03, 0.3, 0.24, 0.23, 0.5));
		Vec3 push = body.minimumTranslationVector(shell);
		check(push != null && push.length() < 0.1 && !body.move(push).intersects(shell), "Shell corner");
		Vec3 back = shell.minimumTranslationVector(body);
		check(back != null && !shell.move(back).intersects(body), "Moving shell corner");
		check(body.move(new Vec3(0.3, 0.3, 0)).minimumTranslationVector(shell) == null, "Hollow interior");
	}

	private static void checkRayOrigin() {
		float a = (float) Math.sin(0.72);
		float b = (float) Math.cos(0.72);
		var box = new OrientedBox(Vec3.ZERO, new Vec3(0.5, 0.5, 0.5),
				new Vec3(b, 0, a), new Vec3(0, 1, 0), new Vec3(-a, 0, b));
		var start = new Vec3(0.21, 0.15, 0.13);
		check(EntityContactBoxes.clip(box, start, start).orElseThrow().position().equals(start), "Inside point");
		check(EntityContactBoxes.clip(box, start, new Vec3(1, 0, 0)).orElseThrow().position().equals(start), "Inside ray");
	}

	private static void checkRope() {
		check(PropRopeSolver.ropePull(-1, 1, 0, false, 1) == 0, "Slack rope");
		check(PropRopeSolver.ropePull(1, 0, 0, true, 1) == 0, "Fixed endpoints");
		check(PropRopeSolver.ropePull(0.5, 2, 0, true, 1) == 0.25, "Rigid rope");
		double soft = PropRopeSolver.ropePull(0.5, 2, 0, false, 0.25);
		check(soft > 0 && soft < 0.25, "Rope compliance");
		check(PropRopeSolver.ropePull(0.001, 2, 5, false, 0.25) == 0, "No compressive force");
	}

	private static void checkAnchor() {
		var tag = new CompoundTag();
		var id = new UUID(23, 47);
		Vec3 pivot = new Vec3(0.25, -0.125, 0.625);
		PhysicsTags.writeAnchor(tag, id);
		tag.putLong("Chunk", -120L);
		tag.put("PivotContact", EntityGlueAnchor.saveVector(pivot));
		var glue = new EntityGlueAnchor(tag);
		check(glue.anchorId.equals(id) && glue.localContact.equals(pivot), "Anchor identity");
		check(glue.save().equals(tag), "Anchor tag round trip");
		check(glue.sample(pivot, 1).equals(pivot), "Anchor initial sample");
		check(glue.sample(Vec3.ZERO, 2).equals(pivot), "Previous anchor position");
		check(glue.sample(Vec3.ZERO, 2).equals(pivot), "Same tick anchor sample");
		check(glue.sample(Vec3.ZERO, 5).equals(Vec3.ZERO), "Stale anchor position");
	}

	private static void checkRest() {
		var pose = new Quaternionf();
		var rest = new PropRestState(Vec3.ZERO, pose, Vec3.ZERO, Vec3.ZERO, 100);
		for (long tick = 100; tick < 119; tick++) {
			check(!rest.ready(tick), "Sleeping too soon");
		}
		check(rest.ready(119) && !rest.continuous(121), "Sleep window");
		rest.markSleeping(Vec3.ZERO, pose, Vec3.ZERO, Vec3.ZERO);
		Vec3 moved = new Vec3(0.02, 0, 0);
		check(!rest.hasDrifted(Vec3.ZERO, pose, 1, Vec3.ZERO, Vec3.ZERO), "Stable support");
		check(rest.hasDrifted(Vec3.ZERO, pose, 1, moved, Vec3.ZERO), "Anchor moved");
		check(rest.hasDrifted(Vec3.ZERO, pose, 1, Vec3.ZERO, null), "Support removed");
		check(rest.hasDrifted(Vec3.ZERO, new Quaternionf().rotateY(0.2F), 1, Vec3.ZERO, Vec3.ZERO), "Rotation");
	}

	private static void checkBigRed() {
		var nodes = new ArrayList<Section>();
		for (int i = 0; i < 200; i++) {
			nodes.add(new Section(new Vec3(12000000 + i * 0.249, 0.1, -9000000 + i * 0.02)));
		}
		var packet = BigRedPhysics.encode(nodes);
		var points = BigRedPhysics.decode(packet);
		check(points.length == 200 && PhysicsTags.readByteArray(packet, "D").length == 598, "Big Red position payload");
		for (int i = 0; i < points.length; i++) {
			check(nodes.get(i).position(1).distanceTo(points[i]) < 0.004, "Accumulated Big Red quantization error");
		}
		var floor = Shapes.create(new AABB(-5, -1, -5, 5, 0, 5));
		var pillar = Shapes.create(new AABB(0, 0, 0, 1, 2, 1));
		BigRedPhysics.Terrain terrain = area -> List.of(floor, pillar);
		nodes.clear();
		for (int i = 0; i < 10; i++) {
			nodes.add(new Section(new Vec3(-0.3, 0.6, 1.45 - i * 0.25)));
		}
		for (int i = 0; i < 30; i++) {
			BigRedPhysics.advance(nodes, terrain, null);
		}
		check(BigRedPhysics.advance(nodes, terrain, null) < 1E-6, "Big Red cannot sleep");
		Vec3 start = nodes.get(0).position(1);
		nodes.get(0).impulse(new Vec3(0.1, 0.15, 0));
		BigRedPhysics.advance(nodes, terrain, null);
		check(nodes.get(0).position(1).y > start.y && nodes.get(0).position(1).x > start.x, "Pinned free end");
		for (int tick = 0; tick < 25; tick++) {
			BigRedPhysics.advance(nodes, terrain, new Vec3(0.85, 0.1, -0.2));
			for (var node : nodes) {
				Vec3 p = node.position(1);
				check(p.y > 0.09 && !pillar.bounds().inflate(0.09).contains(p), "Big Red crossed terrain");
			}
		}
		check(nodes.get(nodes.size() - 1).position(1).x > 0.5, "Big Red failed to slide around pillar");
		for (int i = 1; i < nodes.size(); i++) {
			check(Math.abs(nodes.get(i).position(1).distanceTo(nodes.get(i - 1).position(1)) - 0.25) < 0.03,
					"Stretched Big Red link " + i);
		}
	}

	private static void checkChainPhysics() {
		Vec3 down = new Vec3(0, -1, 0);
		Vec3 anchor = new Vec3(0.12, 1.3, 0);
		var chain = new ChainBodyPhysics(anchor, down);
		double radius = ChainBodyPhysics.NODE_RADIUS;
		var wall = new AABB(-1, 0, -1, 0, 2, 1).inflate(radius);
		var floor = new AABB(-2, -1, -2, 2, 0, 2).inflate(radius);
		chain.brush(new AABB(0, 0.2, -0.1, 0.25, 0.46, 0.1), new Vec3(-0.3, 0, 0.2));
		chain.advance(anchor, down, true, List.of(wall, floor));
		check(chain.node(0, 1).equals(anchor) && chain.node(6, 1).z > 0.02 && Math.abs(chain.node(1, 1).z) < 0.001,
				"Brush must bend the lower links without moving the fixed anchor");
		Vec3 before = chain.node(6, 1);
		chain.recoil(5, 42);
		chain.advance(anchor, down, true, List.of(wall, floor));
		check(chain.node(6, 1).distanceTo(before) > 0.025 && chain.node(6, 0.5F).distanceTo(before.lerp(chain.node(6, 1), 0.5)) < 1E-7,
				"Burst impulse or interpolation missing");
		for (int tick = 0; tick < 60; tick++) {
			chain.advance(anchor, down, true, List.of(wall, floor));
			for (int i = 1; i <= 6; i++) {
				check(chain.node(i, 1).x >= radius, "Chain passed through the wall");
			}
			checkLinks(chain);
		}
		Vec3 stepTop = new Vec3(10, 0.6, 0);
		Vec3 across = new Vec3(1, 0, 0);
		var step = new AABB(9, 0, -1, 10.4, 0.5, 1).inflate(radius);
		var ground = new AABB(9, -1, -1, 12, 0, 1).inflate(radius);
		for (int tick = 0; tick < 80; tick++) {
			chain.advance(stepTop, across, false, List.of(step, ground));
			checkLinks(chain);
			for (int i = 0; i <= 6; i++) {
				Vec3 p = chain.node(i, 1);
				check(p.y >= radius && (p.x >= step.maxX || p.y >= step.maxY), "Chain entered step or ground at " + p);
			}
		}
		check(chain.node(0, 1).distanceTo(stepTop) < 0.2 && chain.node(6, 1).y < 0.25, "Chain failed to drape over step");
		Vec3 low = new Vec3(0, 0.72, 0);
		chain = new ChainBodyPhysics(low, down);
		for (int tick = 0; tick < 40; tick++) {
			chain.advance(low, down, true, List.of(floor));
			checkLinks(chain);
			for (int i = 1; i <= 6; i++) {
				check(chain.node(i, 1).y >= radius, "Lower link penetrated floor");
			}
		}
		check(chain.node(6, 1).horizontalDistance() > 0.25, "Bottom of hanging chain did not bend along ground: "
				+ chain.node(6, 1));
	}

	private static void checkLinks(ChainBodyPhysics chain) {
		for (int i = 1; i <= 6; i++) {
			double length = chain.node(i, 1).distanceTo(chain.node(i - 1, 1));
			check(Math.abs(length - 1.0 / 6) < 1E-4, "Chain link " + i + " has length " + length);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
