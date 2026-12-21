package top.ctnstudio.yearecho.data.server.tag;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

public final class ModItemTagsProvider extends ItemTagsProvider {
	public ModItemTagsProvider(
			PackOutput output,
			CompletableFuture<HolderLookup.Provider> registries,
			CompletableFuture<TagLookup<Block>> blockTags,
			@Nullable ExistingFileHelper existingFiles) {
		super(output, registries, blockTags, YearEcho.MOD_ID, existingFiles);
	}

	private static Item[] items(Block[] blocks) {
		return Arrays.stream(blocks).map(Block::asItem).toArray(Item[]::new);
	}

	@Override
	protected void addTags(HolderLookup.@NotNull Provider lookup) {
		tag(YearEchoItemTags.CHARGEABLE_FIRECRACKERS).add(YearEchoItems.FIRECRACKER_NORMAL.get(), YearEchoItems.FIRECRACKER_MATCH.get(),
				YearEchoItems.FIRECRACKER_LARGE.get());
		tag(YearEchoItemTags.THROWABLE_FIRECRACKERS).addTag(YearEchoItemTags.CHARGEABLE_FIRECRACKERS)
				.add(YearEchoItems.FIRECRACKER_SNAP.get());
		tag(YearEchoItemTags.PLACEABLE_FIRECRACKERS).addTag(YearEchoItemTags.CHARGEABLE_FIRECRACKERS)
				.add(YearEchoItems.BIG_RED_FIRECRACKER.get(), YearEchoItems.FIRECRACKER_TWO_STAGE.get(),
						YearEchoItems.FIRECRACKER_CHAIN.get());
		tag(YearEchoItemTags.FIRECRACKERS).addTag(YearEchoItemTags.PLACEABLE_FIRECRACKERS).addTag(YearEchoItemTags.THROWABLE_FIRECRACKERS);
		tag(YearEchoItemTags.FIREWORK_TUBES).add(YearEchoItems.FIREWORK_TUBE_LONG.get(), YearEchoItems.FIREWORK_TUBE_NORMAL.get(), YearEchoItems.FIREWORK_TUBE_LARGE.get());
		tag(YearEchoItemTags.FIREWORKS).addTag(YearEchoItemTags.FIRECRACKERS).addTag(YearEchoItemTags.FIREWORK_TUBES)
				.add(Items.FIREWORK_ROCKET, YearEchoItems.FIREWORK_SPARKLER.get(), YearEchoItems.SKY_MONKEY.get());
		tag(YearEchoItemTags.PYROTECHNICS).addTag(YearEchoItemTags.FIREWORKS);

		tag(YearEchoItemTags.STICKY_TARGETS).add(YearEchoItems.FIRECRACKER_NORMAL.get());
		tag(YearEchoItemTags.WAXABLE_ITEMS).addTag(YearEchoItemTags.PLACEABLE_FIRECRACKERS).addTag(YearEchoItemTags.FIREWORK_TUBES);
		tag(YearEchoItemTags.UNWAXABLE_ITEMS).addTag(YearEchoItemTags.WAXABLE_ITEMS);
		tag(YearEchoItemTags.FUSES).add(items(ModBlockTagsProvider.fuses()));
		tag(YearEchoItemTags.MULTIBLOCK_LANTERNS).add(items(ModBlockTagsProvider.multiblockLanterns()));
		tag(YearEchoItemTags.LANTERNS).addTag(YearEchoItemTags.MULTIBLOCK_LANTERNS)
				.add(YearEchoItems.RED_LANTERN.get(), YearEchoItems.FESTIVAL_LANTERN.get());
		tag(YearEchoItemTags.WRITABLE_PAPERS).add(items(ModBlockTagsProvider.writablePapers()));
		tag(YearEchoItemTags.PAPER_DECORATIONS).addTag(YearEchoItemTags.WRITABLE_PAPERS)
				.add(YearEchoItems.FU.get(), YearEchoItems.PAPER_CUT.get());
		tag(ItemTags.CREEPER_IGNITERS).add(YearEchoItems.LIGHTER.get());
		tag(YearEchoItemTags.IGNITERS).add(Items.TORCH, Items.SOUL_TORCH, Items.FIRE_CHARGE, YearEchoItems.LIGHTER.get())
				.addTag(Tags.Items.TOOLS_IGNITER);
	}
}
