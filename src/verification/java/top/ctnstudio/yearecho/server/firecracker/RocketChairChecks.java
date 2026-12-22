package top.ctnstudio.yearecho.server.firecracker;

import top.ctnstudio.yearecho.common.entity.firework.RocketChairEngine;

import java.util.ArrayList;
import java.util.List;

final class RocketChairChecks {
	static void run() {
		close(RocketChairEngine.BASE_SPEED, 1.5);
		var slow = new RocketChairEngine<Integer>();
		var full = new RocketChairEngine<Integer>();
		full.restore(100, 0, 0, false);
		slow.restore(5, 0, 0, false);
		close(slow.speed(), full.speed() / 2);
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
		full.restore(100, 10, 0, false);
		full.powder();
		close(full.heat(), 12);
		float peak = full.heat();
		full.thermalTick(true, false, false, false, false, 1);
		if (full.heat() >= peak) { throw new AssertionError("Excess heat did not dissipate"); }
		var engine = new RocketChairEngine<Integer>();
		engine.restore(100, 0, 0, false);
		var blooms = new ArrayList<Integer>();
		for (int tick = 0; tick < 2400; tick++) {
			close(engine.fuel(), 100 - tick / 24.0);
			close(engine.speed(), 1.5 * Math.min(1, (2400 - tick) / 240.0) * (1 + engine.heat() * 0.04));
			engine.thermalTick(true, false, false, false, false, 1);
			engine.advance(true, blooms::add);
		}
		close(engine.fuel(), 0);
		close(engine.speed(), 0);
		close(engine.heat(), 10);
		engine.powder();
		close(engine.fuel(), 100.0 * 5 / 120);
		close(engine.heat(), 12);
		for (int i = 0; i < 23; i++) { engine.powder(); }
		close(engine.fuel(), 100);
		for (int flight = 1; flight <= 3; flight++) { engine.rocket(flight, flight); }
		for (int tick = 0; tick < 45; tick++) {
			close(engine.heat(), 58 + (25 + 35 + 45) / 20.0);
			engine.advance(false, blooms::add);
		}
		if (!blooms.equals(List.of(1, 2, 3))) { throw new AssertionError("Incorrect star expiry order"); }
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
