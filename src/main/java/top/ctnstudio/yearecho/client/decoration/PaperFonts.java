package top.ctnstudio.yearecho.client.decoration;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.zip.ZipInputStream;

final class PaperFonts {
	private static final int MAX_FILE = 24 * 1024 * 1024;
	private static final Font FALLBACK = new Font(Font.DIALOG, Font.PLAIN, 16);
	private final List<String> names = new ArrayList<>();
	private final List<Source> sources = new ArrayList<>();
	private final Map<Integer, Face> loaded = new LinkedHashMap<>(8, 0.75F, true);
	private final ResourceManager resources;
	private boolean discovered;
	private int imported;

	PaperFonts(ResourceManager resources) {
		this.resources = resources;
		add("Dialog", Face::new);
		add("Serif", () -> outline(new Font(Font.SERIF, Font.PLAIN, 16)));
		add("SansSerif", () -> outline(new Font(Font.SANS_SERIF, Font.PLAIN, 16)));
	}

	private static Face outline(Font font) {
		Face face = new Face();
		face.add(font);
		return face;
	}

	private static boolean outlineFile(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".ttf") || lower.endsWith(".otf");
	}

	private static byte[] read(InputStream input, int limit) throws IOException {
		try (input) {
			byte[] data = input.readNBytes(limit + 1);
			if (data.length > limit) {
				throw new IOException("Font asset too large");
			}
			return data;
		}
	}

	private static Font loadFont(InputStream input) throws IOException, FontFormatException {
		return Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(read(input, MAX_FILE)));
	}

	private static void bitmap(Face face, byte[] data, List<String> rows) throws IOException {
		if (rows.isEmpty() || rows.get(0).isEmpty()) {
			return;
		}
		try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			var reader = ImageIO.getImageReadersByFormatName("png").next();
			try {
				reader.setInput(stream);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				if ((long) width * height > 2097152 - face.area) {
					return;
				}
				int columns = rows.get(0).codePointCount(0, rows.get(0).length());
				int cellWidth = width / columns;
				int cellHeight = height / rows.size();
				if (cellWidth == 0 || cellHeight == 0 || cellWidth > 2048 || cellHeight > 2048) {
					return;
				}
				face.area += width * height;
				var sheet = reader.read(0);
				Map<Integer, Glyph> glyphs = new HashMap<>();
				face.providers.add(glyphs::get);
				for (int row = 0; row < rows.size(); row++) {
					int[] codes = rows.get(row).codePoints().limit(columns).toArray();
					for (int column = 0; column < codes.length; column++) {
						if (codes[column] == 0) {
							continue;
						}
						if (face.cells++ >= 8192) {
							return;
						}
						glyphs.putIfAbsent(codes[column], new Glyph(null, sheet.getSubimage(
								column * cellWidth, row * cellHeight, cellWidth, cellHeight)));
					}
				}
			} finally {
				reader.dispose();
			}
		}
	}

	private void add(String name, Source source) {
		names.add(name);
		sources.add(source);
	}

	int count() {
		return names.size();
	}

	String name(int index) {
		return names.get(index);
	}

	void discover() {
		if (discovered || resources == null) {
			return;
		}
		discovered = true;
		var entries = resources.listResources("font", id -> outlineFile(id.getPath()) || id.getPath().endsWith(".json"));
		entries.keySet().stream().sorted().limit(256).forEach(id -> {
			if (outlineFile(id.getPath())) {
				add(id.toString(), () -> outline(loadFont(resources.open(id))));
			} else {
				add(id.getNamespace() + ":" + id.getPath().substring(5, id.getPath().length() - 5), () -> {
					var face = new Face();
					providers(face, id, new HashSet<>());
					if (face.providers.isEmpty()) {
						throw new IOException("No usable font provider");
					}
					return face;
				});
			}
		});
	}

	int importFile(Path file) {
		if (imported >= 8 || file.getFileName() == null || !outlineFile(file.getFileName().toString()) || !Files.isRegularFile(file)) {
			return -1;
		}
		try {
			if (Files.size(file) > MAX_FILE) {
				return -1;
			}
			var font = loadFont(Files.newInputStream(file));
			add(font.getFontName(), () -> outline(font));
			imported++;
			return count() - 1;
		} catch (IOException | FontFormatException invalid) {
			return -1;
		}
	}

	private void providers(Face face, ResourceLocation id, Set<ResourceLocation> seen) {
		if (seen.size() >= 12 || !seen.add(id)) {
			return;
		}
		var stack = resources.getResourceStack(id);
		for (int pack = stack.size() - 1; pack >= 0 && face.definitions++ < 16; pack--) {
			JsonObject json;
			try {
				byte[] bytes = read(stack.get(pack).open(), 1024 * 1024);
				json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
			} catch (IOException | RuntimeException invalid) {
				continue;
			}
			if (!json.has("providers") || !json.get("providers").isJsonArray()) {
				continue;
			}
			for (var element : json.getAsJsonArray("providers")) {
				if (face.attempts++ >= 96) {
					return;
				}
				try {
					provider(face, element.getAsJsonObject(), seen);
				} catch (IOException | FontFormatException | RuntimeException invalid) {
					continue;
				}
			}
		}
	}

	private void provider(Face face, JsonObject provider, Set<ResourceLocation> seen) throws IOException, FontFormatException {
		var filter = provider.getAsJsonObject("filter");
		if (filter != null && filter.has("jp") && filter.get("jp").getAsBoolean()) {
			return;
		}
		String type = provider.get("type").getAsString().replace("minecraft:", "");
		if (type.equals("reference")) {
			var target = ResourceLocation.parse(provider.get("id").getAsString());
			providers(face, target.withPath("font/" + target.getPath() + ".json"), seen);
		} else if (type.equals("ttf")) {
			byte[] data = asset(face, provider.get("file").getAsString(), "font/", MAX_FILE);
			face.add(Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(data)));
		} else if (type.equals("bitmap") && face.area < 2097152 && face.cells < 8192) {
			var rows = new ArrayList<String>();
			for (var row : provider.getAsJsonArray("chars")) {
				rows.add(row.getAsString());
			}
			bitmap(face, asset(face, provider.get("file").getAsString(), "textures/", 4194304), rows);
		} else if (type.equals("unihex") && face.remainingHex > 0) {
			byte[] data = asset(face, provider.get("hex_file").getAsString(), "font/", 4194304);
			try (var zip = new ZipInputStream(new ByteArrayInputStream(data))) {
				for (int index = 0; index < 32; index++) {
					var entry = zip.getNextEntry();
					if (entry == null) {
						break;
					}
					byte[] content = zip.readNBytes(face.remainingHex + 1);
					face.remainingHex -= content.length;
					if (face.remainingHex < 0) {
						return;
					}
					if (entry.getName().endsWith(".hex")) {
						face.providers.add(new Unihex(content));
					}
				}
			}
		}
	}

	private byte[] asset(Face face, String name, String folder, int limit) throws IOException {
		var file = ResourceLocation.parse(name);
		if (!file.getPath().startsWith(folder)) {
			file = file.withPath(folder + file.getPath());
		}
		byte[] data = read(resources.open(file), Math.min(limit, face.remainingFiles));
		face.remainingFiles -= data.length;
		return data;
	}

	private Face face(int index) {
		Face face = loaded.get(index);
		if (face != null) {
			return face;
		}
		try {
			face = sources.get(index).load();
		} catch (IOException | FontFormatException | RuntimeException invalid) {
			face = new Face();
			sources.set(index, Face::new);
			names.set(index, "! " + name(index) + " → Dialog");
		}
		if (loaded.size() >= 4) {
			loaded.remove(loaded.keySet().iterator().next());
		}
		loaded.put(index, face);
		return face;
	}

	int draw(Graphics2D graphics, int index, String text, int size) {
		var face = face(index);
		var fonts = new HashMap<Font, Font>();
		String[] lines = text.split("\n", -1);
		int spacing = Math.round(size * 1.15F);
		int extent = (lines.length - 1) * spacing + size;
		int top = -extent / 2;
		for (String line : lines) {
			int[] codes = line.codePoints().toArray();
			int[] advances = new int[codes.length];
			int total = 0;
			for (int offset = 0; offset < codes.length; offset++) {
				int code = codes[offset];
				var glyph = face.resolve(code);
				advances[offset] = glyph.image != null ? Math.max(1, size * glyph.image.getWidth() / glyph.image.getHeight())
						: graphics.getFontMetrics(fonts.computeIfAbsent(glyph.font, font -> font.deriveFont((float) size))).charWidth(code);
				total += advances[offset];
			}
			extent = Math.max(extent, total);
			int left = -total / 2;
			for (int offset = 0; offset < codes.length; offset++) {
				int code = codes[offset];
				var glyph = face.resolve(code);
				if (glyph.image != null) {
					graphics.drawImage(glyph.image, left, top, advances[offset], size, null);
				} else {
					graphics.setFont(fonts.get(glyph.font));
					var metrics = graphics.getFontMetrics();
					graphics.drawString(Character.toString(code), left, top + (size + metrics.getAscent() - metrics.getDescent()) / 2);
				}
				left += advances[offset];
			}
			top += spacing;
		}
		return extent;
	}

	private interface Source {
		Face load() throws IOException, FontFormatException;
	}

	private record Glyph(Font font, BufferedImage image) {
	}

	private static final class Face {
		private static final Glyph DEFAULT = new Glyph(FALLBACK, null);
		private final List<IntFunction<Glyph>> providers = new ArrayList<>();
		private final Map<Integer, Glyph> resolved = new HashMap<>();
		private int area, cells, definitions, attempts;
		private int remainingFiles = MAX_FILE;
		private int remainingHex = 12 * 1024 * 1024;

		void add(Font font) {
			var glyph = new Glyph(font, null);
			providers.add(code -> font.canDisplay(code) ? glyph : null);
		}

		Glyph resolve(int code) {
			if (resolved.size() >= 1024) {
				resolved.clear();
			}
			return resolved.computeIfAbsent(code, key -> {
				for (var provider : providers) {
					Glyph glyph = provider.apply(key);
					if (glyph != null) {
						return glyph;
					}
				}
				return DEFAULT;
			});
		}
	}

	private static final class Unihex implements IntFunction<Glyph> {
		private final String data;
		private final int[][] offsets = new int[0x1100][];

		Unihex(byte[] bytes) {
			data = new String(bytes, StandardCharsets.ISO_8859_1);
			for (int start = 0; start < data.length(); ) {
				int end = data.indexOf('\n', start);
				if (end < 0) {
					end = data.length();
				}
				int separator = start;
				while (separator < end && separator - start <= 6 && data.charAt(separator) != ':') {
					separator++;
				}
				if (separator < end && separator - start >= 4 && separator - start <= 6) {
					int code = Integer.parseInt(data, start, separator, 16);
					if (Character.isValidCodePoint(code)) {
						int page = code >>> 8;
						if (offsets[page] == null) {
							offsets[page] = new int[256];
						}
						offsets[page][code & 255] = separator + 1;
					}
				}
				start = end + 1;
			}
		}

		@Override
		public Glyph apply(int code) {
			int[] page = offsets[code >>> 8];
			if (page == null || page[code & 255] == 0) {
				return null;
			}
			int start = page[code & 255];
			int end = start;
			while (end < data.length() && end - start <= 128 && Character.digit(data.charAt(end), 16) >= 0) {
				end++;
			}
			int digits = end - start;
			if (digits == 0 || digits > 128 || digits % 32 != 0) {
				return null;
			}
			int width = digits / 4;
			var image = new BufferedImage(width, 16, BufferedImage.TYPE_INT_ARGB);
			for (int index = 0; index < digits; index++) {
				int bits = Character.digit(data.charAt(start + index), 16);
				for (int bit = 0; bit < 4; bit++) {
					int pixel = index * 4 + bit;
					if ((bits & (8 >> bit)) != 0) {
						image.setRGB(pixel % width, pixel / width, 0xFF000000);
					}
				}
			}
			return new Glyph(null, image);
		}
	}
}
