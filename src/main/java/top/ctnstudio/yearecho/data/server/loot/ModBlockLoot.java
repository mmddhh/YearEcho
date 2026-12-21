package top.ctnstudio.yearecho.data.server.loot;

import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.block.festival.FeastBlock;
import top.ctnstudio.yearecho.common.block.festival.GuzhengStandBlock;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Set;

public final class ModBlockLoot extends BlockLootSubProvider {
	public ModBlockLoot(HolderLookup.Provider registries) {
		super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
	}

	@Override
	protected void generate() {
		dropSelf(YearEchoBlocks.FIREWORK_RACK.get());
		dropSelf(YearEchoBlocks.TRASH_BIN.get());
		add(YearEchoBlocks.DUSTPAN.get(), noDrop());
		dropSelf(YearEchoBlocks.FIREWORK_WORKBENCH.get());
		dropSelf(YearEchoBlocks.GREEN_FUSE.get());
		dropSelf(YearEchoBlocks.YELLOW_FUSE.get());
		dropSelf(YearEchoBlocks.RED_FUSE.get());
		dropSelf(YearEchoBlocks.WHITE_FUSE.get());
		dropSelf(YearEchoBlocks.RED_LANTERN.get());
		dropSelf(YearEchoBlocks.INCENSE_BURNER.get());
		dropSelf(YearEchoBlocks.INCENSE.get());
		dropSelf(YearEchoBlocks.PAPER_CUT.get());
		dropSelf(YearEchoBlocks.VERTICAL_COUPLET.get());
		dropSelf(YearEchoBlocks.COUPLET_BANNER.get());
		dropSelf(YearEchoBlocks.FU.get());
		dropSelf(YearEchoBlocks.DIAMOND_PAINTING.get());
		add(YearEchoBlocks.QIN_QIONG_PRINT.get(), this::createDoorTable);
		add(YearEchoBlocks.YUCHI_GONG_PRINT.get(), this::createDoorTable);
		add(YearEchoBlocks.ZHONG_KUI_PRINT.get(), this::createDoorTable);
		add(YearEchoBlocks.CAISHEN_PRINT.get(), this::createDoorTable);
		add(YearEchoBlocks.WHOLE_FISH.get(), this::intactDish);
		add(YearEchoBlocks.POON_CHOI.get(), this::intactDish);
		add(YearEchoBlocks.RICE_CAKE.get(), this::intactDish);
		dropSelf(YearEchoBlocks.PORCELAIN_PLATE.get());
		dropSelf(YearEchoBlocks.KITCHEN_GOD_ALTAR.get());
		dropSelf(YearEchoBlocks.CAISHEN_STATUE.get());
		Block stand = YearEchoBlocks.GUZHENG_STAND.get();
		add(stand, createSingleItemTable(stand).withPool(LootPool.lootPool().add(LootItem.lootTableItem(YearEchoItems.GUZHENG.get()))
				.when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(stand)
						.setProperties(StatePropertiesPredicate.Builder.properties().hasProperty(GuzhengStandBlock.HAS_GUZHENG, true)))));
		dropSelf(YearEchoBlocks.FESTIVAL_LANTERN.get());
		dropSelf(YearEchoBlocks.MEDIUM_RED_LANTERN.get());
		dropSelf(YearEchoBlocks.LARGE_RED_LANTERN.get());
		dropSelf(YearEchoBlocks.MEDIUM_FESTIVAL_LANTERN.get());
		dropSelf(YearEchoBlocks.LARGE_FESTIVAL_LANTERN.get());
	}

	private LootTable.Builder intactDish(Block block) {
		return LootTable.lootTable().withPool(LootPool.lootPool().add(LootItem.lootTableItem(block))
				.when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block)
						.setProperties(StatePropertiesPredicate.Builder.properties().hasProperty(FeastBlock.SERVINGS, 4))));
	}

	@Override
	protected @NotNull Iterable<Block> getKnownBlocks() {
		return BuiltInRegistries.BLOCK.stream()
				.filter(block -> BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(YearEcho.MOD_ID))
				.toList();
	}
}
