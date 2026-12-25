package top.ctnstudio.yearecho.client.decoration;

import top.ctnstudio.yearecho.common.decoration.Ink;

class InkBrush {
	private final int width;
	private final int height;
	private final boolean diamond;

	InkBrush(int width, int height, boolean diamond) {
		this.width = width;
		this.height = height;
		this.diamond = diamond;
	}

	boolean inside(int column, int row) {
		return !diamond || Math.abs(2 * column + 1 - width) + Math.abs(2 * row + 1 - height) <= Ink.SIZE;
	}

	void line(byte[] ink, double fromX, double fromY, double toX, double toY, int diameter, boolean erase) {
		int steps = Math.min(2048, (int) Math.ceil(Math.max(Math.abs(toX - fromX), Math.abs(toY - fromY))));
		for (int step = 0; step <= steps; step++) {
			double progress = steps == 0 ? 1 : (double) step / steps;
			int firstX = (int) Math.floor(fromX + (toX - fromX) * progress) - diameter / 2;
			int firstY = (int) Math.floor(fromY + (toY - fromY) * progress) - diameter / 2;
			stamp(ink, firstX, firstY, diameter, erase);
		}
	}

	private void stamp(byte[] ink, int firstX, int firstY, int diameter, boolean erase) {
		byte value = erase ? 0 : (byte) 255;
		for (int row = Math.max(0, firstY); row < Math.min(height, firstY + diameter); row++) {
			int dy = (row - firstY) * 2 + 1 - diameter;
			for (int column = Math.max(0, firstX); column < Math.min(width, firstX + diameter); column++) {
				int dx = (column - firstX) * 2 + 1 - diameter;
				if (dx * dx + dy * dy <= diameter * diameter && inside(column, row)) {
					ink[row * width + column] = value;
				}
			}
		}
	}
}
