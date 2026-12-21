package top.ctnstudio.yearecho.client.decoration;

import top.ctnstudio.yearecho.common.decoration.Ink;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.StringJoiner;

final class PixelCanvas {
	private static final int HISTORY = 32;
	final int width;
	final int height;
	private final ArrayDeque<State> undo = new ArrayDeque<>();
	private final ArrayDeque<State> redo = new ArrayDeque<>();
	private final boolean diamond;
	private final BufferedImage composite;
	private final int[] colors;
	private final byte[][] rendered;
	private State baseline;
	private State state;
	private boolean dirty = true;
	private PaperFonts.TextBounds textBounds = new PaperFonts.TextBounds(0, 0);

	PixelCanvas(List<String> tiles, boolean horizontal, boolean diamond) {
		width = Ink.SIZE * (horizontal ? tiles.size() : 1);
		height = Ink.SIZE * (horizontal ? 1 : tiles.size());
		this.diamond = diamond;
		state = new State(width, height);
		composite = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		colors = ((DataBufferInt) composite.getRaster().getDataBuffer()).getData();
		rendered = new byte[tiles.size()][];
		for (int index = 0; index < tiles.size(); index++) {
			byte[] tile = Ink.decode(tiles.get(index));
			for (int row = 0; row < Ink.SIZE; row++) {
				System.arraycopy(tile, row * Ink.SIZE, state.ink, offset(index, row), Ink.SIZE);
			}
		}
	}

	private int offset(int index, int row) {
		return row * width + index * (width == Ink.SIZE ? Ink.PIXELS : Ink.SIZE);
	}

	State layer() {
		return state;
	}

	void begin() {
		baseline = new State(state);
	}

	void changed() {
		dirty = true;
	}

	void finish() {
		if (baseline != null && !state.same(baseline)) {
			undo.push(baseline);
			if (undo.size() > HISTORY) {
				undo.removeLast();
			}
			redo.clear();
			changed();
		}
		baseline = null;
	}

	boolean available(boolean forward) {
		return !(forward ? redo : undo).isEmpty();
	}

	void history(boolean forward) {
		if (!available(forward)) {
			return;
		}
		(forward ? undo : redo).push(state);
		state = (forward ? redo : undo).pop();
		changed();
	}

	void clear() {
		begin();
		state = new State(width, height);
		finish();
	}

	private boolean inside(int column, int row) {
		return !diamond || Math.abs(2 * column + 1 - width) + Math.abs(2 * row + 1 - height) <= Ink.SIZE;
	}

	void line(double fromX, double fromY, double toX, double toY, int diameter, boolean erase) {
		int steps = Math.min(2048, (int) Math.ceil(Math.max(Math.abs(toX - fromX), Math.abs(toY - fromY))));
		for (int step = 0; step <= steps; step++) {
			double progress = steps == 0 ? 1 : (double) step / steps;
			int firstX = (int) Math.floor(fromX + (toX - fromX) * progress) - diameter / 2;
			int firstY = (int) Math.floor(fromY + (toY - fromY) * progress) - diameter / 2;
			for (int row = Math.max(0, firstY); row < Math.min(height, firstY + diameter); row++) {
				for (int column = Math.max(0, firstX); column < Math.min(width, firstX + diameter); column++) {
					int dx = (column - firstX) * 2 + 1 - diameter;
					int dy = (row - firstY) * 2 + 1 - diameter;
					if (dx * dx + dy * dy <= diameter * diameter && inside(column, row)) {
						state.ink[row * width + column] = erase ? 0 : (byte) 255;
					}
				}
			}
		}
		changed();
	}

	PaperFonts.TextBounds textBounds() {
		return textBounds;
	}

	byte[][] tiles(PaperFonts fonts) {
		if (!dirty) {
			return rendered;
		}
		for (int index = 0; index < colors.length; index++) {
			colors[index] = state.ink[index] << 24;
		}
		if (state.text.isEmpty()) {
			textBounds = new PaperFonts.TextBounds(0, 0);
		} else {
			var graphics = composite.createGraphics();
			try {
				graphics.translate(state.centerX, state.centerY);
				graphics.rotate(Math.toRadians(state.rotation));
				graphics.setComposite(AlphaComposite.SrcOver.derive(state.opacity / 100.0F));
				graphics.setColor(Color.BLACK);
				graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				textBounds = fonts.draw(graphics, state.font, state.text, state.size, state.vertical, state.autoWrap,
						Math.max(state.size, width - 12), Math.max(state.size, height - 8));
			} finally {
				graphics.dispose();
			}
		}
		for (int index = 0; index < rendered.length; index++) {
			byte[] previous = rendered[index];
			byte[] next = previous;
			for (int row = 0; row < Ink.SIZE; row++) {
				int offset = offset(index, row);
				for (int column = 0; column < Ink.SIZE; column++) {
					int alpha = inside(column, row) ? colors[offset + column] >>> 24 : 0;
					byte value = (byte) (((alpha * 7 + 127) / 255 * 255 + 3) / 7);
					int pixel = row * Ink.SIZE + column;
					if (next == null) {
						next = new byte[Ink.PIXELS];
					}
					if (next == previous && next[pixel] != value) {
						next = previous.clone();
					}
					next[pixel] = value;
				}
			}
			rendered[index] = next;
		}
		dirty = false;
		return rendered;
	}

	String save(PaperFonts fonts) {
		var data = new StringJoiner(".");
		for (var tile : tiles(fonts)) {
			data.add(Ink.encode(tile));
		}
		return data.toString();
	}

	static final class State {
		private final byte[] ink;
		String text = "";
		int font;
		double centerX, centerY, rotation;
		int size = 32;
		int opacity = 100;
		boolean vertical;
		boolean autoWrap = true;

		State(int width, int height) {
			ink = new byte[width * height];
			centerX = width * 0.5;
			centerY = height * 0.5;
		}

		State(State original) {
			ink = original.ink.clone();
			text = original.text;
			font = original.font;
			centerX = original.centerX;
			centerY = original.centerY;
			rotation = original.rotation;
			size = original.size;
			opacity = original.opacity;
			vertical = original.vertical;
			autoWrap = original.autoWrap;
		}

		boolean same(State other) {
			return text.equals(other.text) && font == other.font && centerX == other.centerX && centerY == other.centerY
					&& vertical == other.vertical && autoWrap == other.autoWrap
					&& rotation == other.rotation && size == other.size && opacity == other.opacity && Arrays.equals(ink, other.ink);
		}
	}
}
