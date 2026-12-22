package top.ctnstudio.yearecho.server.firecracker;

import top.ctnstudio.yearecho.common.entity.firework.RocketChairEngine;

import java.util.ArrayList;
import java.util.List;

final class RocketChairChecks {
	static void run() {
		close(RocketChairEngine.BASE_SPEED, 1.5);
		var slow = new RocketChairEngine<Integer>();
		var full = new RocketChairEngine<Integer>();
		slow.restore(5, 0, 0, false);
		close(slow.speed(), full.speed() / 2);
		slow.restore(10, 0, 0, false);
		for (int tick = 0; tick < 55; tick++) {
			if (tick == 20) {
				slow.rocket(2, null);
				full.rocket(2, null);
			}
			slow.thermalTick(true, false, false, false, false, 1);
			full.thermalTick(true, false, false, false, false, 1);
			close(slow.heat(), full.heat());
			slow.advance(true, ignored -> {});
			full.advance(true, ignored -> {});
			if (slow.fuel() <= 0 || slow.speed() >= full.speed()) { throw new AssertionError("Expected slower low-fuel flight"); }
		}
		full.restore(100, 50, 0, false);
		full.powder();
		for (int i = 0; i < 20; i++) {
			float before = full.heat();
			full.thermalTick(true, false, false, false, false, 1);
			if (full.heat() <= before) { throw new AssertionError("Powder heat expired early"); }
			full.advance(true, ignored -> {});
		}
		float peak = full.heat();
		full.thermalTick(true, false, false, false, false, 1);
		if (full.heat() >= peak) { throw new AssertionError("Powder heat did not expire"); }
		var engine = new RocketChairEngine<Integer>();
		var blooms = new ArrayList<Integer>();
		for (int tick = 0; tick < 600; tick++) {
			close(engine.fuel(), 100 - tick / 6.0);
			close(engine.speed(), 1.5 * Math.min(1, (600 - tick) / 60.0));
			engine.thermalTick(true, false, false, false, false, 1);
			engine.advance(true, blooms::add);
		}
		close(engine.fuel(), 0);
		close(engine.speed(), 0);
		if (Math.abs(engine.heat() - 50) >= 0.01) { throw new AssertionError("Unexpected cruising heat " + engine.heat()); }
		engine.powder();
		close(engine.fuel(), 10);
		for (int tick = 0; tick < 20; tick++) {
			close(engine.powderBoost(), (20 - tick) * 0.0005);
			engine.advance(false, blooms::add);
		}
		close(engine.powderBoost(), 0);
		for (int i = 0; i < 120; i++) { engine.powder(); }
		close(engine.powderBoost(), 0.5);
		close(engine.fuel(), 100);
		for (int flight = 1; flight <= 3; flight++) { engine.rocket(flight, flight); }
		for (int tick = 0; tick < 45; tick++) {
			close(engine.rocketBoost(), tick < 25 ? 0.3 : tick < 35 ? 0.2 : 0.1);
			engine.advance(false, blooms::add);
		}
		if (!blooms.equals(List.of(1, 2, 3))) { throw new AssertionError("Incorrect star expiry order"); }
		for (int i = 0; i < 55; i++) { engine.rocket(3, null); }
		close(engine.rocketBoost(), 5);
		close(engine.speed(), 9);
		for (int tick = 0; tick < 45 && !engine.locked(); tick++) {
			engine.thermalTick(true, false, false, false, false, 1);
			engine.advance(true, blooms::add);
		}
		close(engine.heat(), 100);
		for (int tick = 1; tick <= 24; tick++) {
			boolean burst = engine.thermalTick(true, false, false, false, false, 1);
			if (burst != (tick == 24) || !engine.locked()) { throw new AssertionError("Incorrect spin transition"); }
		}
		for (int i = 0; i < 40; i++) {
			engine.thermalTick(false, false, false, false, false, 1);
			if (engine.locked() != (engine.heat() >= 70)) { throw new AssertionError("Incorrect restart threshold"); }
		}
		engine.restore(100, 70, 0, true);
		for (int i = 0; i < 20; i++) { engine.thermalTick(false, false, true, false, true, 1); }
		close(engine.heat(), 0);
	}

	private static void close(double actual, double expected) {
		if (Math.abs(actual - expected) > 0.0002) throw new AssertionError(actual + " != " + expected);
	}
}
