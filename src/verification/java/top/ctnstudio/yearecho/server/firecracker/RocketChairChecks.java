package top.ctnstudio.yearecho.server.firecracker;

import top.ctnstudio.yearecho.world.entity.firework.RocketChairEngine;

import java.util.ArrayList;
import java.util.List;

class RocketChairChecks {
	static void run() {
		checkLaunchSpeed();
		checkRefillsAndCooling();
		checkFlight();
	}

	private static void checkLaunchSpeed() {
		close(RocketChairEngine.BASE_SPEED, 1.5);
		var slow = new RocketChairEngine<Integer>();
		var full = new RocketChairEngine<Integer>();
		full.restore(100, 0, 0, false);
		slow.restore(5, 0, 0, false);
		close(slow.speed(), full.speed() / 2);
		for (int tick = 0; tick < 14; tick++) {
			if (tick == 11) {
				slow.rocket(1, null);
				full.rocket(1, null);
			}
			slow.thermalTick(true, false, false, false, false, 1);
			full.thermalTick(true, false, false, false, false, 1);
			close(slow.heat(), full.heat());
			slow.advance(true, ignored -> {});
			full.advance(true, ignored -> {});
			if (slow.fuel() <= 0 || slow.speed() >= full.speed()) { throw new AssertionError("Expected slower low-fuel flight"); }
		}
	}

	private static void checkFlight() {
		var engine = new RocketChairEngine<Integer>();
		engine.restore(100, 0, 0, false);
		var blooms = new ArrayList<Integer>();
		for (int tick = 0; tick < 300; tick++) {
			close(engine.fuel(), 100 - tick / 3.0);
			close(engine.speed(), 1.5 * Math.min(1, (300 - tick) / 30.0) * (1 + engine.heat() * 0.04));
			engine.thermalTick(true, false, false, false, false, 1);
			engine.advance(true, blooms::add);
		}
		close(engine.fuel(), 0);
		close(engine.speed(), 0);
		close(engine.heat(), 10 * (1 - Math.pow(1 - 0.018 * 0.9, 300)));
		engine.restore(0, 10, 0, false);
		engine.powder();
		close(engine.fuel(), 100.0 / 15);
		close(engine.heat(), 12);
		for (int i = 0; i < 14; i++) { engine.powder(); }
		close(engine.fuel(), 100);
		for (int flight = 1; flight <= 3; flight++) { engine.rocket(flight, flight); }
		for (int tick = 0; tick < 45; tick++) {
			close(engine.heat(), 40 + (25 + 35 + 45) / 20.0);
			engine.advance(false, blooms::add);
		}
		if (!blooms.equals(List.of(1, 2, 3))) { throw new AssertionError("Incorrect star expiry order"); }

		checkOverheat(engine, blooms);
	}

	private static void checkOverheat(RocketChairEngine<Integer> engine, List<Integer> blooms) {
		for (int i = 0; i < 55; i++) { engine.rocket(3, null); }
		close(engine.heat(), 100);
		close(engine.speed(), 7.5);
		for (int tick = 0; tick < 45 && !engine.locked(); tick++) {
			engine.thermalTick(true, false, false, false, false, 1);
			engine.advance(true, blooms::add);
		}
		close(engine.heat(), 100);
		for (int tick = 1; tick <= 24; tick++) {
			boolean burst = engine.thermalTick(true, false, false, false, false, 1);
			if (burst != (tick == 24) || !engine.locked()) { throw new AssertionError("Incorrect spin transition"); }
		}
		for (int i = 0; i < 200; i++) {
			engine.thermalTick(false, false, false, false, false, 1);
			if (engine.locked() != (engine.heat() >= 70)) { throw new AssertionError("Incorrect restart threshold"); }
		}
		engine.restore(100, 70, 0, true);
		for (int i = 0; i < 70; i++) {
			engine.thermalTick(false, false, true, false, true, 1);
			close(engine.heat(), 69 - i);
		}
	}

	private static void checkRefillsAndCooling() {
		var engine = new RocketChairEngine<Integer>();
		engine.restore(100, 10, 0, false);
		engine.powder();
		close(engine.heat(), 12);
		for (int tick = 1; tick <= 13; tick++) {
			engine.thermalTick(true, false, false, false, false, 1);
			close(engine.heat(), Math.max(10, 12 - 0.1625 * tick));
		}
		engine.restore(0, 0, 0, false);
		engine.blazePowder();
		close(engine.fuel(), 100.0 / 3);
		for (int flight = 1; flight <= 3; flight++) {
			engine.restore(0, 0, 0, false);
			engine.rocket(flight, null);
			close(engine.fuel(), (flight * 10 + 15) / 3.0);
		}
	}

	private static void close(double actual, double expected) {
		if (Math.abs(actual - expected) > 0.0002) throw new AssertionError(actual + " != " + expected);
	}
}
