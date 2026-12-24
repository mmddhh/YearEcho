package top.ctnstudio.yearecho.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

public class PortResources {
	private static final String MOD_ID = YearEcho.MOD_ID;
	private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private final Set<Path> written = new HashSet<>();

	public static void main(String[] args) throws IOException {
		new PortResources().generate(Path.of(args[0]), Path.of(args[1]), args.length == 3 && args[2].equals("--sync"));
	}
	private void generate(Path input, Path output, boolean sync) throws IOException {
		try (var files = Files.walk(input)) {
			for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
				String path = input.relativize(file).toString().replace('\\', '/');
				if (!path.endsWith(".json") || path.startsWith(".cache/")) {
					continue;
				}

				JsonObject data = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
				writeForge(output.resolve("1.20.1"), path, data.deepCopy());
				writeNeoForge(output.resolve("26.1.2"), path, data);
			}
		}
		if (written.isEmpty()) {
			throw new IOException("No generated resources in " + input);
		}

		writeForgeCommonTags(output.resolve("1.20.1/data/c/tags/items"));
		if (sync) {
			removeStaleJson(output.resolve("1.20.1"));
			removeStaleJson(output.resolve("26.1.2"));
		}
	}
	private void removeStaleJson(Path version) throws IOException {
		// 两次转换都成功后，才清除生成目录中已失效的 JSON 文件。
		for (String folder : new String[]{"assets", "data"}) {
			Path tree = version.resolve(folder);
			if (!Files.isDirectory(tree)) {
				continue;
			}

			try (var files = Files.walk(tree)) {
				for (Path path : files.filter(Files::isRegularFile).toList()) {
					if (path.toString().endsWith(".json") && !written.contains(path)) {
						Files.deleteIfExists(path);
					}
				}
			}
		}
	}
	private void writeForgeCommonTags(Path output) throws IOException {
		for (String path : new String[]{"gunpowders", "slime_balls", "strings", "sands/colorless", "tools/igniter",
				"rods/wooden", "dyes/red", "dusts/redstone", "ingots/iron", "nuggets/gold", "crops/wheat", "crops/beetroot"}) {
			String source = switch (path) {
				case "gunpowders" -> "#forge:gunpowder";
				case "slime_balls" -> "#forge:slimeballs";
				case "strings" -> "#forge:string";
				case "sands/colorless" -> "#forge:sand/colorless";
				case "tools/igniter" -> "minecraft:flint_and_steel";
				default -> "#forge:" + path;
			};
			JsonArray values = new JsonArray();
			values.add(source);
			JsonObject tag = new JsonObject();
			tag.add("values", values);
			write(output.resolve(path + ".json"), tag);
		}
	}
	private void writeForge(Path output, String path, JsonObject data) throws IOException {
		if (data.has("loader") && data.get("loader").getAsString().equals("neoforge:separate_transforms")) {
			data.addProperty("loader", "forge:separate_transforms");
		}
		if (path.contains("/advancement/")) {
			convertPredicates(data.getAsJsonObject("criteria"));
			if (data.has("display")) {
				JsonObject icon = data.getAsJsonObject("display").getAsJsonObject("icon");
				icon.add("item", icon.remove("id"));
				icon.remove("count");
			}
		} else {
			if (path.contains("/recipe/") && data.has("result")) {
				JsonObject result = data.getAsJsonObject("result");
				result.add("item", result.remove("id"));
			} else {
			if (path.contains("/loot_table/")) {
					convertBlockDrops(data);
				} else {
				if (path.contains("/tags/entity_type/")) {
						convertEntityTypeTag(data);
					}
			}
		}
		}
		String legacyPath = path.replace("/advancement/", "/advancements/").replace("/recipe/", "/recipes/")
				.replace("/loot_table/", "/loot_tables/").replace("/tags/item/", "/tags/items/")
				.replace("/tags/block/", "/tags/blocks/")
				.replace("/tags/entity_type/", "/tags/entity_types/");
		write(output.resolve(legacyPath), data);
	}
	private static void convertEntityTypeTag(JsonObject tag) {
		JsonArray values = new JsonArray();
		for (JsonElement entry : tag.getAsJsonArray("values")) {
			if (entry.isJsonPrimitive() && entry.getAsString().equals("#minecraft:zombies")) {
				values.add("minecraft:zombie_horse");
				values.add("minecraft:zombie");
				values.add("minecraft:zombie_villager");
				values.add("minecraft:zombified_piglin");
				values.add("minecraft:zoglin");
				values.add("minecraft:drowned");
				values.add("minecraft:husk");
			} else {
				values.add(entry);
			}
		}
		tag.add("values", values);
	}
	private static void convertPredicates(JsonElement value) {
		if (value.isJsonArray()) {
			value.getAsJsonArray().forEach(PortResources::convertPredicates);
		} else {
			if (value.isJsonObject()) {
				JsonObject object = value.getAsJsonObject();
				if (object.has("items") && object.get("items").isJsonPrimitive()) {
					String item = object.remove("items").getAsString();
					if (item.startsWith("#")) {
						object.addProperty("tag", item.substring(1));
					} else {
						JsonArray items = new JsonArray();
						items.add(item);
						object.add("items", items);
					}
				}
				object.entrySet().forEach(entry -> convertPredicates(entry.getValue()));
			}
		}
	}
	private static void convertBlockDrops(JsonObject loot) {
		loot.remove("random_sequence");
		if (!loot.has("functions")) {
			return;
		}

		JsonArray functions = new JsonArray();
		for (JsonElement entry : loot.remove("functions").getAsJsonArray()) {
			JsonObject function = entry.getAsJsonObject();
			switch (function.get("function").getAsString()) {
				case "minecraft:copy_components" -> {
					for (JsonElement component : function.getAsJsonArray("include")) {
						String key = component.getAsString();
						if (key.equals(MOD_ID + ":fuse") || key.equals(MOD_ID + ":honeycomb_waterproof")) {
							continue;
						}

						if (!key.equals("minecraft:fireworks")) {
							throw new IllegalArgumentException(key);
						}

						functions.add(JsonParser.parseString("""
								{"function":"minecraft:copy_nbt","source":"block_entity",
								 "ops":[{"source":"Fireworks","target":"Fireworks","op":"replace"}]}
								"""));
					}
				}
				case "minecraft:set_components" -> {
					JsonObject components = function.remove("components").getAsJsonObject();
					String key = MOD_ID + ":honeycomb_waterproof";
					if (components.size() != 1 || !components.has(key) || !components.get(key).getAsBoolean()) {
						throw new IllegalArgumentException(components.toString());
					}
					function.addProperty("function", "minecraft:set_nbt");
					function.addProperty("tag", "{\"" + key + "\":1b}");
					functions.add(function);
				}
				default -> functions.add(function);
			}
		}
		if (functions.size() != 0) {
			loot.add("functions", functions);
		}
	}
	private void writeNeoForge(Path output, String path, JsonObject data) throws IOException {
		if (data.has("loader") && data.get("loader").getAsString().equals("neoforge:separate_transforms")) {
			data = data.getAsJsonObject("base");
		}
		if (path.equals("assets/minecraft/atlases/blocks.json")) {
			// 26.1 中，共用的大鞭炮贴图使用单独的物品图集。
			JsonArray items = new JsonArray();
			var sources = data.getAsJsonArray("sources").iterator();
			while (sources.hasNext()) {
				var sprite = sources.next().getAsJsonObject();
				if (sprite.has("resource") && sprite.get("resource").getAsString().equals(MOD_ID + ":entity/firecracker/large")) {
					items.add(sprite);
					sources.remove();
				}
			}
			if (!items.isEmpty()) {
				JsonObject atlas = new JsonObject();
				atlas.add("sources", items);
				write(output.resolve("assets/minecraft/atlases/items.json"), atlas);
			}
		} else {
			if (path.contains("/recipe/")) {
				if (!data.has("result") && data.get("type").getAsString().startsWith(MOD_ID + ":")) {
					data.remove("category");
				}
				if (data.has("ingredients")) {
					data.add("ingredients", ingredient(data.get("ingredients")));
				}

				if (data.has("key")) {
					for (var entry : data.getAsJsonObject("key").entrySet()) {
						entry.setValue(ingredient(entry.getValue()));
					}
				}
			} else {
			if (path.contains("/advancement/") && data.has("display")) {
					JsonObject display = data.getAsJsonObject("display");
					if (display.has("background")) {
						String texture = display.get("background").getAsString();
						display.addProperty("background", texture.replace(":textures/", ":").replaceFirst("\\.png$", ""));
					}
				} else {
					if (path.contains("/models/item/")) {
						writeItemDefinition(output, path, data);
					}
			}
		}
		}
		write(output.resolve(path), data);
	}

	private void writeItemDefinition(Path output, String path, JsonObject data) throws IOException {
		String item = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
		if (item.equals("firework_sparkler_lit") || item.equals("sanzhuxiang_lit")) {
			return;
		}
		JsonObject model = displayModel(item);
		if (item.equals("firework_sparkler") || item.equals("sanzhuxiang")) {
			data.remove("overrides");
			JsonObject condition = new JsonObject();
			condition.addProperty("type", "minecraft:condition");
			condition.addProperty("property", "minecraft:has_component");
			condition.addProperty("component", MOD_ID + (item.equals("sanzhuxiang") ? ":incense_lit" : ":fuse"));
			condition.add("on_true", displayModel(item + "_lit"));
			condition.add("on_false", model);
			model = condition;
		}
		JsonObject definition = new JsonObject();
		definition.add("model", model);
		write(output.resolve(path.replace("/models/item/", "/items/")), definition);
	}

	private static JsonElement ingredient(JsonElement value) {
		if (value.isJsonArray()) {
			JsonArray entries = new JsonArray();
			value.getAsJsonArray().forEach(element -> entries.add(ingredient(element)));
			return entries;
		}
		JsonObject entry = value.getAsJsonObject();
		if (entry.size() != 1) {
			throw new IllegalArgumentException(entry.toString());
		}

		if (entry.has("item")) {
			return entry.get("item");
		}

		if (entry.has("tag")) {
			return new JsonPrimitive("#" + entry.get("tag").getAsString());
		}

		throw new IllegalArgumentException(entry.toString());
	}
	private static JsonObject displayModel(String item) {
		JsonObject fallback = itemModel(item);
		if (!item.equals("firework_sparkler") && !item.equals("firework_sparkler_lit")
				&& !item.equals("broom") && !item.equals("sanzhuxiang") && !item.equals("sanzhuxiang_lit")
				&& !item.equals("firecracker_large")) {
			return fallback;
		}

		JsonObject icon = itemModel(item);
		icon.addProperty("model", MOD_ID + ":item/gui/" + ModGeoResources.path(item));
		JsonObject gui = new JsonObject();
		gui.addProperty("when", "gui");
		gui.add("model", icon);
		JsonArray cases = new JsonArray();
		cases.add(gui);
		JsonObject select = new JsonObject();
		select.addProperty("type", "minecraft:select");
		select.addProperty("property", "minecraft:display_context");
		select.add("cases", cases);
		select.add("fallback", fallback);
		return select;
	}
	private static JsonObject itemModel(String item) {
		JsonObject model = new JsonObject();
		model.addProperty("type", "minecraft:model");
		model.addProperty("model", MOD_ID + ":item/" + item);
		return model;
	}
	private void write(Path path, JsonObject data) throws IOException {
		Files.createDirectories(path.getParent());
		Files.writeString(path, JSON.toJson(data) + "\n");
		written.add(path);
	}
}