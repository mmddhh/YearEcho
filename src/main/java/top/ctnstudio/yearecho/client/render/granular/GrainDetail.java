package top.ctnstudio.yearecho.client.render.granular;


class GrainDetail {
	private int exactRange = 12;
	private int slow;
	private int fast;

	int range(boolean adaptive, int range) {
		return adaptive ? Math.min(range, exactRange) : range;
	}

	void observe(boolean adaptive, float seconds) {
		if (adaptive && seconds > 0 && seconds < .25f) {
			slow = seconds > .025 ? slow + 1 : Math.max(0, slow - 1);
			fast = seconds < .019 ? fast + 1 : 0;
			if (slow >= 8) {
				exactRange = Math.max(3, exactRange - 2);
				slow = 0;
			}
			if (fast >= 90) {
				exactRange = Math.min(24, exactRange + 2);
				fast = 0;
			}
		}
	}
}
