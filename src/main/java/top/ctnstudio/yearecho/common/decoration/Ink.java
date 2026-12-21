package top.ctnstudio.yearecho.common.decoration;

import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

public final class Ink {
	public static final int SIZE = 64;
	public static final int PIXELS = SIZE * SIZE;
	public static final int MAX_LENGTH = 15;
	public static final int DEFAULT_WIDTH = 1;
	public static final int MAX_WIDTH = 12;
	private static final int PACKED = PIXELS * 3 / 8;
	private static final int MAX_TILE = 2 + PACKED / 3 * 4;
	public static final int MAX_DATA = MAX_LENGTH * (MAX_TILE + 1) - 1;
	private static final Base64.Encoder ENCODER = Base64.getEncoder().withoutPadding();
	private static volatile Map.Entry<String, List<String>> last = Map.entry("", List.of(""));

	public static String encode(byte[] pixels) {
		if (pixels.length != PIXELS) {
			throw new IllegalArgumentException("Invalid tile size");
		}
		byte[] packed = new byte[PACKED];
		boolean empty = true;
		for (int offset = 0, index = 0; offset < PACKED; offset += 3) {
			int bits = 0;
			for (int count = 0; count < 8; count++) {
				bits = bits << 3 | ((pixels[index++] & 255) * 7 + 127) / 255;
			}
			if (bits != 0) {
				empty = false;
			}
			packed[offset] = (byte) (bits >>> 16);
			packed[offset + 1] = (byte) (bits >>> 8);
			packed[offset + 2] = (byte) bits;
		}
		if (empty) {
			return "";
		}
		var compressor = new Deflater(Deflater.BEST_SPEED);
		try {
			compressor.setInput(packed);
			compressor.finish();
			byte[] compressed = new byte[PACKED];
			int length = compressor.deflate(compressed);
			if (compressor.finished() && length < PACKED) {
				return "z:" + ENCODER.encodeToString(Arrays.copyOf(compressed, length));
			}
			return "p:" + ENCODER.encodeToString(packed);
		} finally {
			compressor.end();
		}
	}

	private static byte[] unpack(String tile) {
		if (tile.length() > MAX_TILE || tile.indexOf('=') >= 0 || !(tile.startsWith("z:") || tile.startsWith("p:"))) {
			return null;
		}
		try {
			byte[] data = Base64.getDecoder().decode(tile.substring(2));
			if (tile.charAt(0) == 'p') {
				return data.length == PACKED ? data : null;
			}
			var inflater = new Inflater();
			try {
				inflater.setInput(data);
				byte[] result = new byte[PACKED + 1];
				return inflater.inflate(result) == PACKED && inflater.finished() && inflater.getRemaining() == 0 ? result : null;
			} finally {
				inflater.end();
			}
		} catch (IllegalArgumentException | DataFormatException malformed) {
			return null;
		}
	}

	public static byte[] decode(String tile) {
		byte[] pixels = new byte[PIXELS];
		if (tile.isEmpty()) {
			return pixels;
		}
		byte[] data = unpack(tile);
		if (data == null) {
			return pixels;
		}
		for (int offset = 0, index = 0; offset < PACKED; offset += 3) {
			int bits = (data[offset] & 255) << 16 | (data[offset + 1] & 255) << 8 | (data[offset + 2] & 255);
			for (int shift = 21; shift >= 0; shift -= 3) {
				pixels[index++] = (byte) (((bits >>> shift & 7) * 255 + 3) / 7);
			}
		}
		return pixels;
	}

	static boolean addsInk(String before, String after) {
		if (after.isEmpty() || after.equals(before)) {
			return false;
		}
		byte[] oldPixels = decode(before);
		byte[] newPixels = decode(after);
		for (int index = 0; index < PIXELS; index++) {
			if ((newPixels[index] & 255) > (oldPixels[index] & 255)) {
				return true;
			}
		}
		return false;
	}

	public static boolean current(String data) {
		return !data.isEmpty() && !tiles(data).isEmpty() && data.indexOf(':') >= 0;
	}

	public static boolean valid(String tile) {
		return tile.isEmpty() || unpack(tile) != null;
	}

	public static List<String> tiles(String data) {
		if (data.length() > MAX_DATA) {
			return List.of();
		}
		var cached = last;
		if (cached.getKey().equals(data)) {
			return cached.getValue();
		}
		List<String> result = parse(data);
		last = Map.entry(data, result);
		return result;
	}

	private static List<String> parse(String data) {
		String[] tiles = data.split("\\.", MAX_LENGTH + 1);
		if (tiles.length > MAX_LENGTH) {
			return List.of();
		}
		for (String tile : tiles) {
			if (!valid(tile)) {
				return List.of();
			}
		}
		return List.of(tiles);
	}
}
