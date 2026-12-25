package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.world.phys.shapes.Shapes;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedPhysics;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedPhysics.Section;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.client.creative.CreativeChecks;
import top.ctnstudio.yearecho.client.decoration.FixtureChecks;
import top.ctnstudio.yearecho.client.decoration.InkChecks;
import top.ctnstudio.yearecho.client.granular.GrainConfigChecks;
import top.ctnstudio.yearecho.world.entity.firework.ChainBodyPhysics;
import top.ctnstudio.yearecho.world.entity.physics.BodyMass;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class SimulationChecks {
	public static void main(String[] args) throws IOException {
		MixinChecks.run();
		CreativeChecks.run();
		RocketChairChecks.run();
		PyroChecks.run();
		InkChecks.run();
		FixtureChecks.run();
		checkRescheduling();
		checkDeadlineUpdates();
		checkCollisionGeometry();
		checkSharedContactPoint();
		checkChainPhysics();
		checkBigRed();
		GrainConfigChecks.main(args);
	}
	private static void checkRescheduling() {
		FuseDeadlines deadlines = new FuseDeadlines();
		BlockPos west = new BlockPos(-1, 64, 0);
		BlockPos east = new BlockPos(0, 64, 0);
		deadlines.schedule(west, 2);
		deadlines.schedule(east, 2);
		deadlines.schedule(east, 5);
		deadlines.unload(-1, 0);
		check(!deadlines.hasDue(4), "Stale deadline after unloading and rescheduling");
		deadlines.schedule(east, 5);
		List<BlockPos> due = new ArrayList<>();
		deadlines.drainDue(5, due);
		check(due.equals(List.of(east)), "Duplicate or lost deadline in adjacent chunk");
		deadlines.schedule(east, 12);
		deadlines.schedule(east, 7);
		check(deadlines.hasDue(7), "Earlier deadline ignored");
		deadlines.cancel(east);
		check(!deadlines.hasDue(Long.MAX_VALUE), "Cancelled deadline survived");
	}
	private static void checkDeadlineUpdates() {
		Random random = new Random(981331);
		Map<BlockPos, Long> reference = new HashMap<>();
		FuseDeadlines deadlines = new FuseDeadlines();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int step = 0; step < 20_000; step++) {
			long now = step / 100;
			cursor.set(random.nextInt(48) - 24, 60, random.nextInt(48) - 24);
			switch (random.nextInt(20)) {
				case 0 -> {
					int chunkX = Math.floorDiv(cursor.getX(), 16);
					int chunkZ = Math.floorDiv(cursor.getZ(), 16);
					deadlines.unload(chunkX, chunkZ);
					reference.keySet().removeIf(pos -> Math.floorDiv(pos.getX(), 16) == chunkX
							&& Math.floorDiv(pos.getZ(), 16) == chunkZ);
				}
				case 1 -> {
					deadlines.cancel(cursor);
					reference.remove(cursor);
				}
				case 2 -> checkDue(deadlines, reference, now);
				default -> {
					long tick = now + random.nextInt(15) - 2;
					deadlines.schedule(cursor, tick);
					reference.put(cursor.immutable(), tick);
				}
			}
		}
		checkDue(deadlines, reference, Long.MAX_VALUE);
		checkDue(deadlines, reference, Long.MAX_VALUE);
	}
	private static void checkDue(FuseDeadlines deadlines, Map<BlockPos, Long> reference, long now) {
		Set<BlockPos> expected = new HashSet<>();
		reference.forEach((pos, tick) -> {
			if (tick <= now) {
				expected.add(pos);
			}
		});
		check(deadlines.hasDue(now) == !expected.isEmpty(), "Incorrect earliest deadline at " + now);
		List<BlockPos> due = new ArrayList<>();
		deadlines.drainDue(now, due);
		check(due.size() == expected.size() && expected.equals(new HashSet<>(due)), "Incorrect due group at " + now);
		expected.forEach(reference::remove);
	}
	private static void checkCollisionGeometry() {
		AABB unit = new AABB(0, 0, 0, 1, 1, 1);
		OrientedBox first = OrientedBox.fromAabb(unit);
		OrientedBox second = first.move(new Vec3(3, 0, 0));
		OrientedBox composite = first.withParts(List.of(first, second));
		OrientedBox middle = first.move(new Vec3(1.5, 0, 0));
		check(!composite.intersects(middle), "The gap between parts must remain open");
		check(composite.sweep(middle, new Vec3(2, 0, 0)) == 0.25, "Incorrect earliest part contact");
		check(composite.move(new Vec3(1, 0, 0)).intersects(middle), "Moved parts did not follow the origin");
		check(first.bounds().equals(unit) && second.bounds().equals(unit.move(3, 0, 0)), "Stale bounds after movement");
		check(first.minimumTranslationVector(second) == null, "Separated boxes cannot have penetration");
		check(first.minimumTranslationVector(first) != null, "Identical boxes must overlap");
		var mass = new BodyMass(first);
		var normal = new Vec3(1, 0, 0);
		check(mass.inverseEffectiveMass(first, normal.scale(0.5), normal) == mass.inverseMass,
				"A central contact must not generate torque");
		// 单位立方体 I = m/6，偏心半格的接触增加 (1/2)^2 / I。
		check(Math.abs(mass.inverseEffectiveMass(first, new Vec3(0.5, 0.5, 0), normal)
				- 2.5 * mass.inverseMass) < 1E-12, "Incorrect off-center contact inertia");
	}
	private static void checkSharedContactPoint() {
		OrientedBox face = OrientedBox.fromAabb(new AABB(0, 0, 0, 1, 1, 1));
		Vec3 normal = new Vec3(-1, 0, 0);
		double diagonal = Math.sqrt(0.5);
		OrientedBox tilted = new OrientedBox(new Vec3(1.5, 0.65, 0.5), face.halfExtents(),
				new Vec3(diagonal, diagonal, 0), new Vec3(-diagonal, diagonal, 0), new Vec3(0, 0, 1));
		Vec3 contact = face.sharedContactPoint(tilted, normal);
		check(contact.distanceToSqr(new Vec3(1.5 - diagonal, 0.65, 0.5)) < 1.0E-12,
				"Face contact must use the incident edge, not the face center");
		check(contact.distanceToSqr(tilted.sharedContactPoint(face, normal.scale(-1))) < 1.0E-12,
				"Contact point depends on body order");
		OrientedBox parallel = face.move(new Vec3(0.8, 0.2, 0.0));
		check(face.sharedContactPoint(parallel, normal).distanceToSqr(new Vec3(0.9, 0.6, 0.5)) < 1.0E-12,
				"Parallel faces must share the midpoint of the contact patch");
	}
	private static void checkBigRed() {
		var nodes = new ArrayList<Section>();
		for (int i = 0; i < 200; i++) {
			nodes.add(new Section(new Vec3(12000000 + i * 0.249, 0.1, -9000000 + i * 0.02)));
		}
		var packet = BigRedPhysics.encode(nodes);
		var points = BigRedPhysics.decode(packet);
		check(points.length == 200 && packet.getByteArray("D").length == 598, "Big Red position payload");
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
		Vec3 start = nodes.getFirst().position(1);
		nodes.getFirst().impulse(new Vec3(0.1, 0.15, 0));
		BigRedPhysics.advance(nodes, terrain, null);
		check(nodes.getFirst().position(1).y > start.y && nodes.getFirst().position(1).x > start.x, "Pinned free end");
		for (int tick = 0; tick < 25; tick++) {
			BigRedPhysics.advance(nodes, terrain, new Vec3(0.85, 0.1, -0.2));
			for (var node : nodes) {
				Vec3 p = node.position(1);
				check(p.y > 0.09 && !pillar.bounds().inflate(0.09).contains(p), "Big Red crossed terrain");
			}
		}
		check(nodes.getLast().position(1).x > 0.5, "Big Red failed to slide around pillar");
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
