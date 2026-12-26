package top.ctnstudio.yearecho.server.firecracker;

import top.ctnstudio.yearecho.client.render.granular.GrainSimulationChecks;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.network.clientbound.BlastProfile;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsChecks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.client.creative.CreativeChecks;
import top.ctnstudio.yearecho.client.decoration.FixtureChecks;
import top.ctnstudio.yearecho.client.decoration.InkChecks;
import top.ctnstudio.yearecho.client.granular.GrainConfigChecks;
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
		MixinChecks.run(args);
		CreativeChecks.run();
		RocketChairChecks.run();
		PyroChecks.run();
		PhysicsChecks.run();
		checkPrograms();
		GrainSimulationChecks.run();
		InkChecks.run();
		FixtureChecks.run();
		checkRescheduling();
		checkDeadlineUpdates();
		checkCollisionGeometry();
		checkSharedContactPoint();
		GrainConfigChecks.main(args);
	}
	private static void checkPrograms() {
		var shot = FireworkProgram.Shot.festival();
		var program = new FireworkProgram(200, 40, List.of(shot, shot));
		check(program.equals(FireworkProgram.decode(program.encode())), "Firework program round trip");
		check(FireworkProgram.decode("v1;0;1;" + shot.encode()) == null, "Invalid fuse accepted");
		check(Style.STRING_POP.blast() == BlastProfile.STRING, "String burst profile");
		check(Style.STRING_FINALE.blast() == Style.STRING_POP.blast(), "Inconsistent string blast");
		check(Style.LARGE.blast().grainSpeed > Style.STANDARD.blast().grainSpeed, "Large blast speed");
		for (Style style : Style.values()) {
			check(Style.fromId(style.ordinal()) == style, "Burst style ID");
		}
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
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
