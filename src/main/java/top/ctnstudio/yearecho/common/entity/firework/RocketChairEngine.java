package top.ctnstudio.yearecho.common.entity.firework;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class RocketChairEngine<T> {
	public static final double BASE_SPEED = 1.5;
	public static final int SPIN_TICKS = 24;
	private static final double BURN = 100.0 / 600;
	private final List<Pulse<T>> rockets = new ArrayList<>();
	private final int[] powder = new int[20];
	private int cursor;
	private final List<Integer> rocketHeat = new ArrayList<>();
	private final int[] powderHeat = new int[20];
	private int heatCursor, activePowderHeat;
	private double fuel = 100;
	private float heat;
	private int spin;
	private boolean locked;

	private static final class Pulse<T> {
		int ticks;
		final T star;

		Pulse(int ticks, T star) {
			this.ticks = ticks;
			this.star = star;
		}
	}

	public void restore(double fuel, float heat, int spin, boolean locked) {
		this.fuel = Math.clamp(fuel, 0, 100);
		this.heat = heat;
		this.spin = spin;
		this.locked = locked;
	}

	public double fuel() { return fuel; }
	public float heat() { return heat; }
	public int spin() { return spin; }
	public boolean locked() { return locked; }

	public void refill(int amount) {
		fuel = Math.min(100, fuel + amount);
	}

	public void powder() {
		refill(10);
		powder[cursor]++;
		powderHeat[heatCursor]++;
		activePowderHeat++;
	}

	public void rocket(int flight, T star) {
		int duration = flight * 10 + 15;
		rockets.add(new Pulse<>(duration, star));
		rocketHeat.add(duration);
	}

	public double powderBoost() {
		int total = 0;
		for (int i = 0; i < powder.length; i++) {
			total += powder[(cursor + i) % powder.length] * (i == 0 ? 20 : i);
		}
		return Math.min(0.5, total * 0.0005);
	}

	public double rocketBoost() {
		return Math.min(5, rockets.size() * 0.1);
	}

	public T colorSource() {
		for (int i = rockets.size() - 1; i >= 0; i--) {
			if (rockets.get(i).star != null) return rockets.get(i).star;
		}
		return null;
	}

	public double speed() {
		return speed(fuel, powderBoost() + rocketBoost());
	}

	static double speed(double fuel, double boost) {
		return BASE_SPEED * Math.min(1, fuel / 10) * (1 + boost);
	}

	public void advance(boolean powered, Consumer<T> bloom) {
		if (powered) {
			fuel -= BURN;
			if (fuel < 1.0E-9) { fuel = 0; }
		}
		cursor = (cursor + 1) % powder.length;
		powder[cursor] = 0;
		heatCursor = (heatCursor + 1) % powderHeat.length;
		activePowderHeat -= powderHeat[heatCursor];
		powderHeat[heatCursor] = 0;
		rocketHeat.replaceAll(ticks -> ticks - 1);
		rocketHeat.removeIf(ticks -> ticks == 0);
		rockets.removeIf(pulse -> {
			if (--pulse.ticks > 0) { return false; }
			if (pulse.star != null) { bloom.accept(pulse.star); }
			return true;
		});
	}

	/** Returns true only on the transition from uncontrolled spin to locked free fall. */
	public boolean thermalTick(boolean powered, boolean automatic, boolean bamboo, boolean nether,
	                           boolean submerged, float environment) {
		if (submerged) {
			spin = 0;
			heat = Math.max(0, heat - 4);
		} else if (spin > 0) {
			return --spin == 0;
		} else {
			float cooling = environment * (bamboo ? 1.15F : 1) * (nether ? 0.55F : 1);
			if (powered && fuel > 0 && !locked) {
				double load = (automatic ? 82 : 0) + activePowderHeat * 3.5 + rocketHeat.size() * 12;
				double rate = 0.018 + Math.min(load, 120) * 0.0002;
				double delta = 50 + load - heat;
				heat += (float) (delta * rate * (delta > 0 ? (bamboo ? 1 : 0.90) * (nether ? 1.35 : 1) : cooling)
						- Math.max(0, heat - 50) * 0.006 * (environment - 1) * (bamboo ? 1.15 : 1));
				if (heat >= 100) {
					heat = 100;
					spin = SPIN_TICKS;
					locked = true;
				}
			} else {
				heat = Math.max(0, heat - 0.85F * cooling);
			}
		}
		if (heat < 70) { locked = false; }
		return false;
	}
}
