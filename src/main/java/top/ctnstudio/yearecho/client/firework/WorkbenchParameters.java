package top.ctnstudio.yearecho.client.firework;

import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.client.gui.FestivalWidgets;

class WorkbenchParameters {
	static int min(int row) {
		return switch (row) {
			case 0, 1, 2 -> 0;
			case 4, 5 -> 2;
			case 6 -> 12;
			case 7 -> 8;
			default -> 1;
		};
	}

	static int max(int row) {
		return switch (row) {
			case 0, 1, 2 -> 255;
			case 3 -> 3;
			case 6 -> 240;
			case 7 -> 80;
			case 8 -> 200;
			default -> 40;
		};
	}

	static int constrain(int row, int value) {
		return Math.max(min(row), Math.min(max(row), value));
	}

	static void setShot(int[] values, int colorTab, int row, int value) {
		if (row < 3) {
			int shift = 16 - row * 8;
			values[colorTab + 1] = (Math.max(0, values[colorTab + 1]) & ~(255 << shift)) | value << shift;
			return;
		}

		values[row + 3] = value;
	}
}
