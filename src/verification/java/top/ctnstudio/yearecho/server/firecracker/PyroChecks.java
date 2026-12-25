package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseTiming;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.WireBurnTiming;

class PyroChecks {
	static void run() {
		checkWire();
		checkDeadlines();
		checkBlast();
	}

	private static void checkWire() {
		WireBurnTiming wire = new WireBurnTiming();
		int[] entries = {-1, -1, -1, -1};
		wire.update(entries, 10, 0);
		check(wire.duration() == 5 && wire.center() == 0, "isolated wire");
		wire.update(entries, 10, 2);
		check(wire.duration() == 2, "blast fuse");
		wire.length(0, 0.5F);
		wire.length(1, 1.5F);
		wire.length(2, 0.5F);
		entries[0] = 0;
		entries[1] = 2;
		wire.update(entries, 10, 0);
		check(wire.center() == 5 && wire.finish(1) == 11 && wire.duration() == 11, "meeting fronts");
		check(wire.outward(2) == 10 && !wire.shouldSpread(2, 0, 9, false), "early spread");
		check(wire.shouldSpread(2, 0, 10, false) && !wire.shouldSpread(2, 4, 10, true), "duplicate spread");
		check(!wire.shouldSpread(0, 0, 11, true) && !wire.shouldSpread(3, 0, 11, true), "backflow");
		wire.length(0, 0);
		wire.update(entries, 10, 0);
		check(wire.center() == 5 && wire.finish(0) == -1, "removed arm");
	}

	private static void checkDeadlines() {
		check(FuseTiming.remaining(103, 100, 5) == 3 && FuseTiming.remaining(99, 100, 5) == 0, "expiry");
		check(FuseTiming.deadline(100, 5, 10) == 105 && FuseTiming.deadline(100, 5, -1) == 100, "clamp");
		check(FuseTiming.needsShorterFuse(102, 100), "chain ignition");
		check(!FuseTiming.needsShorterFuse(101, 100) && !FuseTiming.needsShorterFuse(99, 100), "delayed fuse");
	}

	private static void checkBlast() {
		check(BlastDamage.damage(6, BlastDamage.falloff(0, 3)) == 6, "center");
		check(BlastDamage.damage(6, BlastDamage.falloff(2.25, 3)) == 3, "half radius");
		check(BlastDamage.falloff(9, 3) == 0 && BlastDamage.falloff(16, 3) == 0, "edge");
		check(BlastDamage.damage(0, 1) == 0, "zero damage");
		check(BlastDamage.ordinaryDamage(6, true, true) == 0, "double fishing damage");
		check(BlastDamage.ordinaryDamage(6, true, false) == 6, "underwater player");
		Vec3 lift = BlastDamage.impulse(Vec3.ZERO, 0.32, 0.10, 0.5);
		check(lift.x == 0 && lift.z == 0 && lift.y == 0.05, "center lift");
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
