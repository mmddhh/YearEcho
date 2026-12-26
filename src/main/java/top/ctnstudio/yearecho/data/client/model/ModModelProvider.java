package top.ctnstudio.yearecho.data.client.model;

import java.util.List;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import top.ctnstudio.yearecho.common.block.firecracker.BigRedCrackerBlock;
import top.ctnstudio.yearecho.common.block.festival.FeastBlock;
import top.ctnstudio.yearecho.common.block.festival.GuzhengStandBlock;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.data.PackOutput;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.loaders.SeparateTransformsModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.ModelProvider;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.registries.DeferredBlock;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public final class ModModelProvider extends BlockStateProvider {
	private static final String PLACEHOLDER = "block/unfinished";

	public ModModelProvider(PackOutput output, ExistingFileHelper existingFiles) {
		super(output, YearEcho.MOD_ID, existingFiles);
	}

	private static void fuseWireBox(
			BlockModelBuilder model,
			float minX, float minY, float minZ,
			float maxX, float maxY, float maxZ) {
		model.element().from(minX, minY, minZ).to(maxX, maxY, maxZ)
				.allFaces((direction, face) -> face.texture("#wire").uvs(0, 0, 16, 16).tintindex(0));
	}

	private static void fuseWireArm(MultiPartBlockStateBuilder parts, EnumProperty<RedstoneSide> direction,
	                                int rotation, ModelFile arm, ModelFile climb) {
		parts.part().modelFile(arm).rotationY(rotation).addModel()
				.condition(FuseWireBlock.LIT, false).condition(direction, RedstoneSide.SIDE).end();
		parts.part().modelFile(climb).rotationY(rotation).addModel()
				.condition(FuseWireBlock.LIT, false).condition(direction, RedstoneSide.UP).end();
	}

	@Override
	protected void registerStatesAndModels() {
		simpleBlock(YearEchoBlocks.TRASH_BIN.get(), models().getExistingFile(modLoc("block/trash_bin")));
		horizontalBlock(YearEchoBlocks.DUSTPAN.get(), models().getExistingFile(modLoc("block/dustpan")));
		simpleBlock(YearEchoBlocks.FIREWORK_RACK.get(), models().getExistingFile(modLoc("block/firework_rack")));
		simpleBlock(YearEchoBlocks.FIREWORK_WORKBENCH.get(), models().getExistingFile(modLoc("block/firework_workbench")));
		GeoParticleAtlas.BLOCKS.forEach(this::registerGeoPropBlock);
		registerFuseWireBlocks();

		registerItemModels();
		registerFestivalBlocks();
	}

	private void registerFestivalBlocks() {
		for (var dish : List.of(YearEchoBlocks.WHOLE_FISH, YearEchoBlocks.POON_CHOI, YearEchoBlocks.RICE_CAKE)) {
			getVariantBuilder(dish.get()).forAllStates(state -> ConfiguredModel.builder()
					.modelFile(festival(dish.getId().getPath() + "_" + state.getValue(FeastBlock.SERVINGS))).build());
		}
		getVariantBuilder(YearEchoBlocks.FIRECRACKER_BIG_RED.get()).forAllStatesExcept(state -> {
			String kind = state.getValue(BigRedCrackerBlock.HANGING) ? "hanging" : "floor";
			String path = "firecracker_big_red_" + kind + "_" + state.getValue(BigRedCrackerBlock.SEGMENTS);
			return ConfiguredModel.builder().modelFile(festival(path)).build();
		}, FirecrackerWaterproof.COATED, BigRedCrackerBlock.LIT);
		simpleBlock(YearEchoBlocks.KITCHEN_GOD_ALTAR.get(), festival("kitchen_god_altar"));
		horizontalBlock(YearEchoBlocks.CAISHEN_STATUE.get(), festival("caishen_statue"));
		horizontalBlock(YearEchoBlocks.GUZHENG_STAND.get(), state ->
				festival(state.getValue(GuzhengStandBlock.HAS_GUZHENG) ? "guzheng_playing" : "guzheng_stand"));
		registerFixture(YearEchoBlocks.RED_LANTERN, "lantern_round");
		registerFixture(YearEchoBlocks.MEDIUM_RED_LANTERN, "lantern_round");
		registerFixture(YearEchoBlocks.LARGE_RED_LANTERN, "lantern_round");
		registerFixture(YearEchoBlocks.MEDIUM_FESTIVAL_LANTERN, "festival_lantern");
		registerFixture(YearEchoBlocks.LARGE_FESTIVAL_LANTERN, "festival_lantern");
		registerFixture(YearEchoBlocks.FESTIVAL_LANTERN, "festival_lantern");
		registerFixture(YearEchoBlocks.INCENSE_BURNER, "incense_burner");
		registerFixture(YearEchoBlocks.INCENSE, "incense");
	}

	private ModelFile festival(String path) {
		return models().getExistingFile(modLoc("block/festival/" + path));
	}

	private void registerFixture(DeferredBlock<? extends Block> block, String particle) {
		var model = models().getBuilder("block/" + block.getId().getPath()).texture("particle", modLoc("block/" + particle));
		simpleBlock(block.get(), model);
	}

	private void registerGeoPropBlock(DeferredBlock<? extends Block> block) {
		String path = block.getId().getPath();
		var model = models().getBuilder("block/" + path)
				.texture("particle", ModGeoResources.textureSprite(block.getId()));
		simpleBlock(block.get(), model);
	}

	private void registerFuseWireBlocks() {
		float inner = 8.0F - FuseWireBlock.MODEL_HALF_WIDTH;
		float outer = 8.0F + FuseWireBlock.MODEL_HALF_WIDTH;
		float base = FuseWireBlock.MODEL_BASE_Y;
		float top = base + FuseWireBlock.MODEL_HEIGHT;
		var center = fuseWireModel("center");
		fuseWireBox(center, inner, base, inner, outer, top, outer);
		var arm = fuseWireModel("arm");
		fuseWireBox(arm, inner, base, 0.0F, outer, top, inner);
		var climb = fuseWireModel("climb");
		fuseWireBox(climb, inner, base, 0.0F, outer, top, inner);
		fuseWireBox(climb, inner, top, 0.0F, outer, top + 16.0F, FuseWireBlock.MODEL_HEIGHT);
		var lit = fuseWireModel("lit");

		for (var block : new FuseWireBlock[]{YearEchoBlocks.GREEN_FUSE.get(), YearEchoBlocks.YELLOW_FUSE.get(), YearEchoBlocks.RED_FUSE.get(), YearEchoBlocks.WHITE_FUSE.get()}) {
			var parts = getMultipartBuilder(block);
			parts.part().modelFile(center).addModel().condition(FuseWireBlock.LIT, false).end();
			parts.part().modelFile(lit).addModel().condition(FuseWireBlock.LIT, true).end();
			fuseWireArm(parts, FuseWireBlock.NORTH, 0, arm, climb);
			fuseWireArm(parts, FuseWireBlock.EAST, 90, arm, climb);
			fuseWireArm(parts, FuseWireBlock.SOUTH, 180, arm, climb);
			fuseWireArm(parts, FuseWireBlock.WEST, 270, arm, climb);
		}
	}

	private BlockModelBuilder fuseWireModel(String part) {
		var texture = modLoc("block/fuse_wire");
		return models().getBuilder("block/fuse_wire_" + part).ao(false)
				.texture("particle", texture).texture("wire", texture);
	}

	private void registerItemModels() {
		for (var item : YearEchoItems.ITEMS.getEntries()) {
			if (item == YearEchoItems.FIREWORK_SPARKLER) {
				continue;
			}
			String path = item.getId().getPath();
			if (item == YearEchoItems.GUZHENG || item == YearEchoItems.DIZI || item == YearEchoItems.SUONA
					|| item == YearEchoItems.DALUO || item == YearEchoItems.NAOBO
					|| item == YearEchoItems.XIAOLUO || item == YearEchoItems.ERHU) {
				itemModels().withExistingParent(path, modLoc("festival/instrument/" + path));
			} else if (item == YearEchoItems.GOLDEN_SNAKE_SCORE) {
				itemModels().withExistingParent(path, mcLoc("item/generated")).texture("layer0", modLoc("item/ensemble_score"));
			} else if (item == YearEchoItems.RED_ENVELOPE) {
				var sealed = itemModels().withExistingParent("red_envelope_sealed", mcLoc("item/generated"))
						.texture("layer0", modLoc("item/red_envelope_sealed"));
				itemModels().withExistingParent(path, mcLoc("item/generated"))
						.texture("layer0", modLoc("item/red_envelope_open"))
						.override().predicate(modLoc("sealed"), 1.0F).model(sealed).end();
			} else if (item == YearEchoItems.DUSTPAN || item == YearEchoItems.TRASH_BIN) {
				itemModels().withExistingParent(path, modLoc("block/" + path));
			} else if (item == YearEchoItems.WHOLE_FISH) {
				itemModels().getBuilder(path).parent(festival(path + "_4"));
			} else if (item == YearEchoItems.GRAIN_SHOVEL) {
				itemModels().withExistingParent(path, modLoc("festival/" + path));
			} else if (item == YearEchoItems.WRITING_BRUSH) {
				itemModels().withExistingParent(path, modLoc("festival/brush_handheld")).texture("layer0", modLoc("item/" + path));
			} else if (item == YearEchoItems.BROOM || item == YearEchoItems.FIRECRACKER_LARGE || item == YearEchoItems.INCENSE) {
				heldModel(path);
			} else if (item == YearEchoItems.MEDIUM_RED_LANTERN || item == YearEchoItems.LARGE_RED_LANTERN) {
				itemModels().withExistingParent(path, modLoc("festival/red_lantern"));
			} else if (item == YearEchoItems.MEDIUM_FESTIVAL_LANTERN || item == YearEchoItems.LARGE_FESTIVAL_LANTERN) {
				itemModels().withExistingParent(path, modLoc("festival/festival_lantern"));
			} else if (item == YearEchoItems.RED_LANTERN || item == YearEchoItems.FESTIVAL_LANTERN || item == YearEchoItems.INCENSE_BURNER) {
				itemModels().withExistingParent(path, modLoc("festival/" + path));
			} else if (!ModGeoResources.path(path).equals(path) && itemModels().existingFileHelper.exists(
					modLoc("item/" + ModGeoResources.path(path)), ModelProvider.TEXTURE)) {
				itemModels().withExistingParent(path, mcLoc("item/generated"))
						.texture("layer0", modLoc("item/" + ModGeoResources.path(path)));
			} else if (itemModels().existingFileHelper.exists(modLoc("item/" + path), ModelProvider.TEXTURE)) {
				itemModels().basicItem(item.get());
			} else {
				itemModels().withExistingParent(path, mcLoc("item/generated")).texture("layer0", modLoc(PLACEHOLDER));
			}
		}

		var sparklerLit = heldModel("firework_sparkler_lit");
		heldModel(YearEchoItems.FIREWORK_SPARKLER.getId().getPath())
				.override()
				.predicate(modLoc("lit"), 1.0F)
				.model(sparklerLit)
				.end();
	}

	private ItemModelBuilder heldModel(String name) {
		var models = itemModels();
		return models.getBuilder(name).guiLight(BlockModel.GuiLight.FRONT)
				.texture("particle", modLoc("item/" + ModGeoResources.path(name)))
				.customLoader(SeparateTransformsModelBuilder::begin)
				.base(models.nested().parent(models.getExistingFile(modLoc("festival/" + ModGeoResources.path(name)))))
				.perspective(ItemDisplayContext.GUI, models.nested().parent(models.getExistingFile(modLoc("festival/gui/" + ModGeoResources.path(name)))))
				.end();
	}
}
