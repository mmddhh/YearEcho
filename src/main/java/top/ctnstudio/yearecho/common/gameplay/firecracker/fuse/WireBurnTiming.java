package top.ctnstudio.yearecho.common.gameplay.firecracker.fuse;

/** 四个水平分支共用同一时间轴。负数表示没有入口或无需向外传火。 */
public class WireBurnTiming {
	private final float[] lengths = new float[4];
	private final float[] outward = new float[4];
	private final float[] finish = new float[4];
	private float center;
	private float duration;

	public void length(int arm, float length) {
		lengths[arm] = length;
	}

	public float center() { return center; }
	public float duration() { return duration; }
	public float outward(int arm) { return outward[arm]; }
	public float finish(int arm) { return finish[arm]; }

	public static float travel(float length, int tierTicks, int blastTicks) {
		return blastTicks > 0 ? blastTicks : length * Math.max(1, tierTicks);
	}

	public void update(int[] entries, int tierTicks, int blastTicks) {
		center = centerArrival(entries, tierTicks);
		float last = center;
		boolean connected = false;
		for (int arm = 0; arm < lengths.length; arm++) {
			outward[arm] = -1;
			finish[arm] = -1;
			if (lengths[arm] <= 0) {
				continue;
			}

			connected = true;
			float ticks = travel(lengths[arm], tierTicks, blastTicks);
			int entry = entries[arm];
			if (entry < 0) {
				outward[arm] = center + ticks;
				finish[arm] = outward[arm];
			} else {
				// 中心先着火时，两端同时燃烧，按相遇时刻结束该分支。
				float inward = entry + ticks;
				finish[arm] = center < inward ? (entry + center + ticks) * 0.5F : inward;
			}
			last = Math.max(last, finish[arm]);
		}
		if (!connected && last <= 0) {
			last = blastTicks > 0 ? blastTicks : tierTicks * 0.5F;
		}
		duration = Math.max(1, last);
	}

	private float centerArrival(int[] entries, int tierTicks) {
		float earliest = Float.POSITIVE_INFINITY;
		for (int arm = 0; arm < lengths.length; arm++) {
			if (entries[arm] >= 0) {
				float length = lengths[arm] > 0 ? lengths[arm] : 0.5F;
				earliest = Math.min(earliest, entries[arm] + travel(length, tierTicks, 0));
			}
		}
		return Float.isFinite(earliest) ? earliest : 0;
	}

	public boolean shouldSpread(int arm, int mask, int elapsed, boolean finishing) {
		return (mask & 1 << arm) == 0 && outward[arm] >= 0 && (finishing || elapsed >= outward[arm]);
	}
}
