package top.ctnstudio.yearecho.client.creative;

import com.google.gson.JsonParser;
import top.ctnstudio.yearecho.YearEcho;

import javax.imageio.ImageIO;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class CreativeChecks {
	public static void run() throws IOException {
		checkBanners();
		checkModels();
		checkModelParent("firework/rocket_chair", "minecraft:builtin/entity");
		for (String variant : List.of("oak", "bamboo")) {
			checkTexture("gui/rocket_chair_" + variant, 64);
			checkTexture("entity/firework/rocket_chair_" + variant, 128);
			checkModelParent(variant + "_rocket_chair", YearEcho.MOD_ID + ":item/firework/rocket_chair");
		}
	}

	private static void checkModelParent(String item, String parent) throws IOException {
		String path = "/assets/" + YearEcho.MOD_ID + "/models/item/" + item + ".json";
		try (var stream = CreativeChecks.class.getResourceAsStream(path)) {
			check(stream != null, "Missing model " + item);
			var model = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			check(parent.equals(model.get("parent").getAsString()), "Wrong model parent for " + item);
		}
	}

	private static void checkTexture(String path, int size) throws IOException {
		try (var stream = CreativeChecks.class.getResourceAsStream("/assets/" + YearEcho.MOD_ID + "/textures/" + path + ".png")) {
			check(stream != null, "Missing texture " + path);
			var image = ImageIO.read(stream);
			check(image.getWidth() == size && image.getHeight() == size, "Wrong texture size " + path);
		}
	}
	private static void checkBanners() throws IOException {
		check(CreativeTabScreenState.nextRow(0) == 0 && CreativeTabScreenState.nextRow(9) == 1
				&& CreativeTabScreenState.nextRow(10) == 2, "Creative row alignment");
		for (String id : List.of("fireworks", "decoration", "food", "other")) {
			String path = "/assets/" + YearEcho.MOD_ID + "/textures/gui/creative/" + id + ".png";
			try (var stream = CreativeChecks.class.getResourceAsStream(path)) {
				check(stream != null, "Missing banner " + id);
				var banner = ImageIO.read(stream);
				check(banner.getWidth() == 162 && banner.getHeight() == 36, "Wrong banner dimensions " + id);
			}
		}
	}
	private static void checkModels() throws IOException {
		var root = CreativeChecks.class.getResource("/assets/" + YearEcho.MOD_ID + "/");
		check(root != null, "Missing assets on verification classpath");
		Path assets = Path.of(URI.create(root.toExternalForm()));
		try (var files = Files.walk(assets.resolve("models"))) {
			for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
				var model = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
				check(model.size() > 0, "Invisible empty model: " + file);
				if (model.has("parent") && "minecraft:item/generated".equals(model.get("parent").getAsString())) {
					String layer = model.getAsJsonObject("textures").get("layer0").getAsString();
					check(!layer.equals("minecraft:missingno"), "Generated item skips missingno: " + file);
					if (layer.startsWith(YearEcho.MOD_ID + ":")) {
						Path texture = assets.resolve("textures").resolve(layer.substring(layer.indexOf(':') + 1) + ".png");
						check(Files.isRegularFile(texture), "Missing item texture: " + texture);
					}
				}
			}
		}
	}
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
