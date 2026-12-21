package top.ctnstudio.yearecho.data.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class PaperModels implements DataProvider {
	private static final String BLOCK = YearEcho.MOD_ID + ":block/";
	private static final String DECORATION = BLOCK + "decoration/";
	private final Path assets;

	public PaperModels(PackOutput output) {
		assets = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK).resolve(YearEcho.MOD_ID);
	}

	private static JsonObject variant(String model, Direction face) {
		JsonObject variant = new JsonObject();
		variant.addProperty("model", BLOCK + model);
		switch (face) {
			case NORTH -> variant.addProperty("y", 180);
			case EAST -> variant.addProperty("y", 270);
			case WEST -> variant.addProperty("y", 90);
			case UP -> variant.addProperty("x", 90);
			case DOWN -> variant.addProperty("x", 270);
			case SOUTH -> {
			}
		}
		return variant;
	}

	private static JsonObject faceModel(String texture, int turn, boolean flipped) {
		JsonObject model = JsonParser.parseString("""
				{"render_type":"minecraft:cutout", "ambientocclusion":false,
				 "elements":[{"from":[0,0,0],"to":[16,16,0.05],"faces":{
				 "south":{"uv":[0,0,16,16],"texture":"#particle"}}}]}
				""").getAsJsonObject();
		JsonObject textures = new JsonObject();
		textures.addProperty("particle", texture);
		model.add("textures", textures);
		JsonArray elements = model.getAsJsonArray("elements");
		JsonObject face = elements.get(0).getAsJsonObject().getAsJsonObject("faces").getAsJsonObject("south");
		face.addProperty("rotation", turn);
		if (flipped) {
			face.add("uv", JsonParser.parseString("[16,0,0,16]"));
		}
		return model;
	}

	@Override
	public String getName() {
		return "Festival paper faces";
	}

	@Override
	public CompletableFuture<?> run(CachedOutput cache) {
		List<CompletableFuture<?>> tasks = new ArrayList<>();
		for (String name : List.of("fu", "diamond_painting", "vertical_couplet", "couplet_banner")) {
			boolean strip = name.contains("couplet");
			JsonObject variants = new JsonObject();
			tasks.add(special(cache, variants, "special=true", name, name + (strip ? "_1" : "")));
			for (int index = 0; index < (strip ? 3 : 4); index++) {
				String model = name + "_" + index;
				JsonObject paper = faceModel(DECORATION + (strip ? model : name), strip ? 0 : index * 90, false);
				tasks.add(DataProvider.saveStable(cache, paper, assets.resolve("models/block/decoration/" + model + ".json")));
				for (Direction face : Direction.values()) {
					if (strip && face.getAxis().isVertical()) {
						continue;
					}
				variants.add("special=false,facing=" + face.getSerializedName() + (strip ? ",part=" : ",turn=") + index, variant("decoration/" + model, face));
				}
			}
			JsonObject states = new JsonObject();
			states.add("variants", variants);
			tasks.add(DataProvider.saveStable(cache, states, assets.resolve("blockstates/" + name + ".json")));
		}
		windowCutout(cache, tasks);
		for (var print : List.of(YearEchoBlocks.QIN_QIONG_PRINT, YearEchoBlocks.YUCHI_GONG_PRINT,
				YearEchoBlocks.ZHONG_KUI_PRINT, YearEchoBlocks.CAISHEN_PRINT)) {
			String name = print.getId().getPath();
			JsonObject variants = new JsonObject();
			for (DoubleBlockHalf half : DoubleBlockHalf.values()) {
				String texture = name + "_" + half.getSerializedName();
				String key = "half=" + half.getSerializedName();
				tasks.add(special(cache, variants, key + ",special=true", texture, texture));
				for (boolean flipped : List.of(false, true)) {
					String model = texture + (flipped ? "_flipped" : "");
					tasks.add(DataProvider.saveStable(cache, faceModel(DECORATION + texture, 0, flipped), assets.resolve("models/block/decoration/" + model + ".json")));
					for (Direction face : Direction.Plane.HORIZONTAL) {
						variants.add(key + ",special=false,flipped=" + flipped + ",facing=" + face.getSerializedName(), variant("decoration/" + model, face));
					}
				}
			}
			JsonObject states = new JsonObject();
			states.add("variants", variants);
			tasks.add(DataProvider.saveStable(cache, states, assets.resolve("blockstates/" + name + ".json")));
		}
		return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
	}

	private void windowCutout(CachedOutput cache, List<CompletableFuture<?>> tasks) {
		String name = YearEchoBlocks.PAPER_CUT.getId().getPath();
		JsonObject variants = new JsonObject();
		String pane = name + "_pane";
		JsonObject paper = faceModel(DECORATION + name + "_panel", 0, false);
		JsonObject element = paper.getAsJsonArray("elements").get(0).getAsJsonObject();
		// 玻璃板表面距相邻方块的公共边界向内 7 像素。
		element.add("from", JsonParser.parseString("[0,0,-7]"));
		element.add("to", JsonParser.parseString("[16,16,-6.95]"));
		element.getAsJsonObject("faces").add("north", JsonParser.parseString("{\"uv\":[16,0,0,16],\"texture\":\"#particle\"}"));
		tasks.add(DataProvider.saveStable(cache, paper, assets.resolve("models/block/decoration/" + pane + ".json")));
		for (Direction face : Direction.Plane.HORIZONTAL) {
			variants.add("pane=false,facing=" + face.getSerializedName(), variant("decoration/" + name, face));
			variants.add("pane=true,facing=" + face.getSerializedName(), variant("decoration/" + pane, face));
		}
		JsonObject states = new JsonObject();
		states.add("variants", variants);
		tasks.add(DataProvider.saveStable(cache, states, assets.resolve("blockstates/" + name + ".json")));
	}

	private CompletableFuture<?> special(CachedOutput cache, JsonObject variants, String key, String name, String texture) {
		variants.add(key, variant("decoration/" + name + "_special", Direction.SOUTH));
		JsonObject invisible = new JsonObject();
		JsonObject particles = new JsonObject();
		particles.addProperty("particle", DECORATION + texture);
		invisible.add("textures", particles);
		return DataProvider.saveStable(cache, invisible, assets.resolve("models/block/decoration/" + name + "_special.json"));
	}
}
