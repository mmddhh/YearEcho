package top.ctnstudio.yearecho.data.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public final class GeoParticleAtlas implements DataProvider {

	private final Path atlas;

	public GeoParticleAtlas(PackOutput output) {
		atlas = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK).resolve("minecraft/atlases/blocks.json");
	}

	private static JsonObject sprite(String texture) {
		JsonObject sprite = new JsonObject();
		sprite.addProperty("type", "minecraft:single");
		sprite.addProperty("resource", texture);
		return sprite;
	}

	private static CompletableFuture<?> save(CachedOutput cache, Path path, JsonArray sources) {
		JsonObject definition = new JsonObject();
		definition.add("sources", sources);
		return DataProvider.saveStable(cache, definition, path);
	}

	@Override
	public CompletableFuture<?> run(CachedOutput cache) {
		JsonArray sources = new JsonArray();
		var held = sprite(ModGeoResources.textureSprite(YearEchoItems.FIRECRACKER_LARGE.getId()).toString());
		sources.add(held);
		return save(cache, atlas, sources);
	}

	@Override
	public String getName() {
		return "Festival model sprites";
	}
}
