package top.ctnstudio.yearecho.common.entity.firework;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class RocketChairEngine<T> {
	public static final double BASE_SPEED = 1.5;
	public static final int SPIN_TICKS = 24;
	public static final int CAPACITY_SECONDS = 30;
	private static final double BURN = 100.0 / (CAPACITY_SECONDS * 20);
	public static final float CRUISE_HEAT = 10;
	private final List<Pulse<T>> rockets = new ArrayList<>();
	private double fuel;
	private float heat;
	private int spin;
	private boolean locked;

	private static class Pulse<T> {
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

	private void refill(int ticks, float temperature) {
		fuel = Math.min(100, fuel + ticks * BURN);
		heat = Math.min(100, heat + temperature);
	}

	public void blazePowder() {
		refill(5 * 20, 5);
	}

	public void powder() {
		refill(20, 2);
	}

	public void rocket(int flight, T star) {
		int duration = flight * 10 + 15;
		refill(duration, duration / 20F);
		if (star != null) {
			rockets.add(new Pulse<>(duration, star));
		}
	}

	public T colorSource() {
		return rockets.isEmpty() ? null : rockets.getLast().star;
	}

	static float boost(float heat) {
		return heat * 0.04F;
	}

	void burn() {
		fuel -= BURN;
		if (fuel < 1E-9) {
			fuel = 0;
		}
	}

	public double speed() {
		return speed(fuel, heat);
	}

	static double speed(double fuel, float heat) {
		return BASE_SPEED * Math.min(1, fuel / 10) * (1 + boost(heat));
	}

	public void advance(boolean burning, Consumer<T> bloom) {
		if (burning) {
			burn();
		}
		rockets.removeIf(pulse -> {
			if (--pulse.ticks > 0) {
				return false;
			}
			bloom.accept(pulse.star);
			return true;
		});
	}

	/** Returns true only on the transition from uncontrolled spin to locked free fall. */
	public boolean thermalTick(boolean powered, boolean automatic, boolean bamboo, boolean nether,
							   boolean submerged, float environment) {
		if (submerged) {
			spin = 0;
			heat = Math.max(0, heat - 4);
		} else {
			if (spin > 0) {
				if (--spin == 0) {
					fuel = 0;
					rockets.clear();
					return true;
				}
			} else {
				float cooling = environment * (bamboo ? 1.15F : 1) * (nether ? 0.55F : 1);
				if (!powered || fuel <= 0 || locked) {
					heat = Math.max(0, heat - 0.65F * cooling);
				} else {
					// 无人升空仍会失控过热，正常驾驶只向巡航温度收敛。
					float target = automatic ? 132 : CRUISE_HEAT;
					float rate = automatic ? 0.0344F : (heat > target ? 0.012F : 0.018F);
					float response = heat < target ? (bamboo ? 1 : 0.9F) * (nether ? 1.35F : 1) : cooling;
					if (heat < 100) {
						heat += (target - heat) * rate * response;
						if (Math.abs(target - heat) < 0.01F) {
							heat = target;
						}
					}
					if (heat >= 100) {
						heat = 100;
						spin = SPIN_TICKS;
						locked = true;
					}
				}
			}
		}
		if (heat < 70) {
			locked = false;
		}
		return false;
	}
}
