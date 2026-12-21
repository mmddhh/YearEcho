package top.ctnstudio.yearecho.data;

import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import top.ctnstudio.yearecho.data.client.lang.EnUsLanguageProvider;
import top.ctnstudio.yearecho.data.client.lang.ZhCnLanguageProvider;
import top.ctnstudio.yearecho.data.client.model.GeoParticleAtlas;
import top.ctnstudio.yearecho.data.client.model.ModModelProvider;
import top.ctnstudio.yearecho.data.client.model.PaperModels;
import top.ctnstudio.yearecho.data.server.advancement.ModAdvancementProvider;
import top.ctnstudio.yearecho.data.server.loot.ModBlockLoot;
import top.ctnstudio.yearecho.data.server.recipe.ModRecipeProvider;
import top.ctnstudio.yearecho.data.server.tag.ModBlockTagsProvider;
import top.ctnstudio.yearecho.data.server.tag.ModEntityTypeTagsProvider;
import top.ctnstudio.yearecho.data.server.tag.ModItemTagsProvider;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.List;
import java.util.Set;

public final class ModDataGenerators {
	public static void gather(GatherDataEvent event) {
		var generator = event.getGenerator();
		var output = generator.getPackOutput();
		var registries = event.getLookupProvider();
		var existingFiles = event.getExistingFileHelper();

		generator.addProvider(event.includeClient(), new ModModelProvider(output, existingFiles));
		generator.addProvider(event.includeClient(), new GeoParticleAtlas(output));
		generator.addProvider(event.includeClient(), new PaperModels(output));
		generator.addProvider(event.includeClient(), new EnUsLanguageProvider(output));
		generator.addProvider(event.includeClient(), new ZhCnLanguageProvider(output));

		generator.addProvider(event.includeServer(), new ModEntityTypeTagsProvider(output, registries, existingFiles));
		var blockTags = generator.addProvider(event.includeServer(), new ModBlockTagsProvider(output, registries, existingFiles));
		generator.addProvider(event.includeServer(), new ModItemTagsProvider(output, registries,
				blockTags.contentsGetter(), existingFiles));
		generator.addProvider(event.includeServer(), new ModRecipeProvider(output, registries));
		generator.addProvider(event.includeServer(), new ModAdvancementProvider(output, registries, existingFiles));
		generator.addProvider(event.includeServer(), new LootTableProvider(output, Set.of(),
				List.of(new LootTableProvider.SubProviderEntry(ModBlockLoot::new, LootContextParamSets.BLOCK),
						new LootTableProvider.SubProviderEntry(lookup -> tables -> {
							var coins = LootItem.lootTableItem(YearEchoItems.COPPER_COIN.get())
									.apply(SetItemCountFunction.setCount(UniformGenerator.between(3, 6)));
							tables.accept(YearEchoEntityTypes.NIAN_BEAST.get().getDefaultLootTable(),
									LootTable.lootTable().withPool(LootPool.lootPool().add(coins)));
						}, LootContextParamSets.ENTITY)),
				registries));
	}
}
