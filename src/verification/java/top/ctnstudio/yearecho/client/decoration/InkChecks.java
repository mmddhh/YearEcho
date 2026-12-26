package top.ctnstudio.yearecho.client.decoration;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import top.ctnstudio.yearecho.common.decoration.Ink;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class InkChecks {
	public static void main(String[] args) throws IOException {
		run();
		if (args.length == 2) {
			var fonts = pack(List.of(Files.readString(Path.of(args[0]))),
					Map.of("minecraft:font/unifont.zip", Files.readAllBytes(Path.of(args[1]))));
			var canvas = new PixelCanvas(List.of(""), true, false);
			canvas.layer().font = 3;
			canvas.layer().size = 16;
			canvas.layer().text = "福";
			int count = 0;
			for (byte pixel : Ink.decode(canvas.save(fonts))) {
				if (pixel == -1) {
					count++;
				}
			}

			check(count == 93, "Vanilla Unifont U+798F");
		}
	}
	public static void run() throws IOException {
		check(Ink.SIZE == 64 && Ink.encode(new byte[Ink.PIXELS]).isEmpty(), "Blank pixel tile");
		byte[] noise = new byte[Ink.PIXELS];
		new Random(1234).nextBytes(noise);
		String noisy = Ink.encode(noise);
		check(noisy.startsWith("p:") && noisy.equals(Ink.encode(Ink.decode(noisy))), "Dense pixel round trip");
		String full = String.join(".", Collections.nCopies(15, noisy));
		check(full.length() == Ink.MAX_DATA && full.getBytes(StandardCharsets.UTF_8).length + 64 <= 32767
				&& Ink.current(full) && Ink.tiles(full).size() == 15, "Max packet budget including framing");
		check(!Ink.current("p:AA") && !Ink.current(noisy + ".z:!") && !Ink.current(".".repeat(14))
				&& Ink.current(".".repeat(14) + noisy), "Validate whole artwork, including empty edge tiles");
		check(Ink.tiles(".".repeat(14)).equals(Collections.nCopies(15, "")), "Clear all 15 tiles");
		check(Ink.tiles(full + ".").isEmpty() && Ink.tiles(".".repeat(15)).isEmpty(), "Oversized artwork");
		check(!Ink.valid("IAAA") && !Ink.valid("z:AAAA") && !Ink.valid("p:AA") && !Ink.valid("z:!"), "Invalid or legacy data");
		var output = new ByteArrayOutputStream();
		try (var zip = new DeflaterOutputStream(output)) {
			zip.write(new byte[Ink.PIXELS * 128]);
		}
		check(!Ink.valid("z:" + Base64.getEncoder().withoutPadding().encodeToString(output.toByteArray())), "Oversized inflation");
		var fonts = new PaperFonts(null);
		checkPack();
		for (boolean horizontal : List.of(true, false)) {
			var dense = new PixelCanvas(Ink.tiles(full), horizontal, false);
			check(dense.save(fonts).equals(full), "Full canvas round trip");
			byte[] before = dense.tiles(fonts)[0];
			byte[] original = before.clone();
			dense.line(0, 0, 63, 63, 2, false);
			check(before != dense.tiles(fonts)[0] && Arrays.equals(before, original), "Never mutate uploaded preview");
			var saved = Ink.tiles(dense.save(fonts));
			for (int index = 0; index < saved.size(); index++) {
				check(Arrays.equals(Ink.decode(saved.get(index)), dense.tiles(fonts)[index]), "Preview equals saved alpha");
			}
		}
		var canvas = new PixelCanvas(List.of("", "", ""), true, false);
		var unchanged = canvas.tiles(fonts)[2];
		canvas.begin();
		canvas.line(32, 32, 96, 32, 1, false);
		canvas.finish();
		var line = canvas.tiles(fonts);
		check(line[0][32 * 64 + 63] == -1 && line[1][32 * 64] == -1 && line[1][31 * 64] == 0, "One pixel seamless brush");
		check(unchanged == line[2] && line == canvas.tiles(fonts), "Unchanged texture cache");
		String painted = canvas.save(fonts);
		check(painted.startsWith("z:") && painted.length() < 200 && Ink.tiles(painted).get(2).isEmpty(), "Sparse compression");
		String compressed = Ink.tiles(painted).get(0);
		byte[] payload = Base64.getDecoder().decode(compressed.substring(2));
		for (int delta : List.of(-1, 1)) {
			String malformed = Base64.getEncoder().withoutPadding().encodeToString(Arrays.copyOf(payload, payload.length + delta));
			check(!Ink.valid("z:" + malformed), "Truncated or trailing compressed data");
		}
		canvas.begin();
		canvas.line(63, 32, 65, 32, 3, true);
		canvas.finish();
		check(canvas.tiles(fonts)[1][32 * 64] == 0, "Pixel eraser");
		canvas.history(false);
		check(canvas.save(fonts).equals(painted), "Undo");
		canvas.history(true);
		check(!canvas.save(fonts).equals(painted), "Redo");
		checkTextLayout(fonts);
	}

	private static void checkTextLayout(PaperFonts fonts) throws IOException {
		var text = new PixelCanvas(List.of("", ""), false, false);
		text.begin();
		text.layer().text = "A\nB";
		text.layer().opacity = 50;
		text.finish();
		String words = text.save(fonts);
		var tiles = Ink.tiles(words);
		check(tiles.size() == 2 && !tiles.contains(""), "Multiline composition");
		for (byte alpha : Ink.decode(tiles.get(0))) {
			check((alpha & 255) <= 146, "Text opacity");
		}

		text.begin();
		text.layer().rotation = 90;
		text.layer().centerX += 8;
		text.layer().size = 18;
		text.finish();
		check(!words.equals(text.save(fonts)), "Editable text transform");
		text.history(false);
		check(text.save(fonts).equals(words), "Text transform undo");
		check(new PixelCanvas(tiles, false, false).save(fonts).equals(words), "Reload flattened artwork");
		var banner = new PixelCanvas(List.of("", "", ""), true, false);
		banner.begin();
		banner.layer().size = 20;
		banner.layer().text = "ABCD";
		banner.finish();
		String horizontal = banner.save(fonts);
		banner.begin();
		banner.layer().vertical = true;
		banner.finish();
		String columns = banner.save(fonts);
		check(banner.textBounds().height() == 41 && !columns.equals(horizontal), "Automatic vertical columns");
		banner.begin();
		banner.layer().autoWrap = false;
		banner.finish();
		check(!columns.equals(banner.save(fonts)) && banner.textBounds().height() == 83, "Disable column wrapping");
		banner.history(false);
		check(columns.equals(banner.save(fonts)), "Undo wrap");
		banner.history(false);
		check(horizontal.equals(banner.save(fonts)), "Undo vertical layout");
		banner.history(true);
		banner.history(true);
		check(banner.layer().vertical && !banner.layer().autoWrap, "Redo layout options");
		banner.layer().text = "AB\nCD";
		banner.changed();
		check(columns.equals(banner.save(fonts)), "Manual and automatic columns match");
		banner.layer().text = "A\n ";
		banner.changed();
		var middle = banner.tiles(fonts)[1];
		int balance = 0;
		for (int i = 0; i < middle.length; i++) {
			if (middle[i] != 0) {
				balance += i % Ink.SIZE < Ink.SIZE / 2 ? -1 : 1;
			}
		}
		check(balance > 0, "First column must be on the right");
		banner.layer().text = "ABCD";
		banner.layer().rotation = 90;
		banner.changed();
		banner.tiles(fonts);
		var frame = new TextFrame(banner, 0, 0, Ink.SIZE, 320, 152);
		check(frame.halfHeight > frame.halfWidth && frame.corner(frame.centerX - frame.halfHeight, frame.centerY + frame.halfWidth),
				"Rotated rectangular text handles");
		var square = new PixelCanvas(List.of(""), false, false);
		square.layer().text = "WWWWWW";
		square.tiles(fonts);
		check(square.textBounds().height() > square.layer().size, "Automatic horizontal wrapping");
		var diamond = new PixelCanvas(List.of(""), false, true);
		diamond.line(0, 0, 32, 32, 2, false);
		check(diamond.tiles(fonts)[0][0] == 0 && diamond.tiles(fonts)[0][32 * 64 + 32] == -1, "Diamond clipping");
		check(fonts.importFile(Path.of("invalid.txt")) < 0, "Invalid font import");
		var localFont = Path.of(System.getProperty("java.home"), "lib", "fonts", "LucidaSansRegular.ttf");
		String override = System.getenv("YEARECHO_TEST_FONT");
		if (override != null) {
			localFont = Path.of(override);
		}

		if (Files.isRegularFile(localFont)) {
			int index = fonts.importFile(localFont);
			check(index >= 3, "TTF import");
			text.layer().font = index;
			text.changed();
			check(!Ink.tiles(text.save(fonts)).contains(""), "Imported font rendering");
			var packed = pack(List.of("{\"providers\":[{\"type\":\"ttf\",\"file\":\"test:font/sample.ttf\"}]}"),
					Map.of("test:font/sample.ttf", Files.readAllBytes(localFont)));
			text.layer().font = 3;
			text.changed();
			String artwork = text.save(packed);
			text.changed();
			check(packed.name(3).equals("test:sample") && artwork.equals(text.save(fonts)), "Pack TTF matches drag-in");
		}
	}
	private static void checkPack() throws IOException {
		var png = new ByteArrayOutputStream();
		var image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, 0xFFFFFFFF);
		ImageIO.write(image, "png", png);
		var zip = new ByteArrayOutputStream();
		try (var output = new ZipOutputStream(zip)) {
			output.putNextEntry(new ZipEntry("sample.hex"));
			output.write(("798F:" + "F".repeat(64) + "\n1F600:" + "F".repeat(64)).getBytes(StandardCharsets.US_ASCII));
		}
		var fonts = pack(List.of("""
				{"providers":[{"type":"unihex","hex_file":"test:font/sample.zip"}]}
				""", """
				{"providers":[{"type":"reference","id":"test:sample"},
				{"type":"ttf","file":"test:missing.ttf"},
				{"type":"minecraft:bitmap","file":"test:font/sample.png","chars":["😀"]}]}
				"""), Map.of("test:textures/font/sample.png", png.toByteArray(), "test:font/sample.zip", zip.toByteArray()));
		var canvas = new PixelCanvas(List.of(""), true, false);
		canvas.layer().font = 3;
		canvas.layer().text = "😀福";
		canvas.layer().autoWrap = false;
		byte[] pixels = Ink.decode(canvas.save(fonts));
		check(pixels[16 * 64] == -1 && pixels[47 * 64 + 31] == 0, "High priority bitmap after bad provider and cycle");
		check(pixels[16 * 64 + 32] == -1 && pixels[47 * 64 + 63] == -1, "Lower priority unihex fallback");
		canvas.layer().autoWrap = true;
		canvas.changed();
		pixels = Ink.decode(canvas.save(fonts));
		check(canvas.textBounds().width() == 32 && canvas.textBounds().height() == 69
				&& pixels[16] == -1 && pixels[31 * 64 + 16] == 0 && pixels[35 * 64 + 16] == -1,
				"Wrap between complete bitmap and unihex code points");
	}
	private static PaperFonts pack(List<String> layers, Map<String, byte[]> files) {
		var loader = InkChecks.class.getClassLoader();
		var pack = (PackResources) Proxy.newProxyInstance(loader, new Class<?>[]{PackResources.class},
				(proxy, method, args) -> { throw new AssertionError(method); });
		var stack = layers.stream().map(json -> new Resource(pack,
				() -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))).toList();
		var resources = (ResourceManager) Proxy.newProxyInstance(loader, new Class<?>[]{ResourceManager.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "listResources" -> Map.of(ResourceLocation.parse("test:font/sample.json"), stack.get(stack.size() - 1));
					case "getResourceStack" -> stack;
					case "open" -> {
						byte[] bytes = files.get(args[0].toString());
						if (bytes == null) {
							throw new IOException("Missing asset");
						}

						yield new ByteArrayInputStream(bytes);
					}
					default -> throw new AssertionError(method);
				});
		var fonts = new PaperFonts(resources);
		fonts.discover();
		return fonts;
	}
	private static void check(boolean result, String message) {
		if (!result) {
			throw new AssertionError(message);
		}
	}
}
