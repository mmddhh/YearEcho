package top.ctnstudio.yearecho.data.client.model;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.data.PackOutput;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.ModelProvider;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;
import net.neoforged.neoforge.client.model.generators.loaders.SeparateTransformsModelBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.registries.DeferredBlock;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.world.block.festival.FeastBlock;
import top.ctnstudio.yearecho.world.block.festival.GuzhengStandBlock;
import top.ctnstudio.yearecho.world.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.List;

public class ModModelProvider extends BlockStateProvider {
	private static final String PLACEHOLDER = "block/common/unfinished";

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
		simpleBlock(YearEchoBlocks.TRASH_BIN.get(), blockModel("tool/trash_bin"));
		horizontalBlock(YearEchoBlocks.DUSTPAN.get(), blockModel("tool/dustpan"));
		simpleBlock(YearEchoBlocks.FIREWORK_RACK.get(), blockModel("firework/firework_rack"));
		simpleBlock(YearEchoBlocks.FIREWORK_WORKBENCH.get(), blockModel("firework/firework_workbench"));
		registerFuseWireBlocks();

		registerItemModels();
		registerFestivalBlocks();
	}

	private void registerFestivalBlocks() {
		for (var dish : List.of(YearEchoBlocks.WHOLE_FISH, YearEchoBlocks.POON_CHOI, YearEchoBlocks.RICE_CAKE)) {
			getVariantBuilder(dish.get()).forAllStates(state -> ConfiguredModel.builder()
					.modelFile(blockModel("food/" + dish.getId().getPath() + "_" + state.getValue(FeastBlock.SERVINGS))).build());
		}
		simpleBlock(YearEchoBlocks.PORCELAIN_PLATE.get(), blockModel("food/porcelain_plate"));
		simpleBlock(YearEchoBlocks.KITCHEN_GOD_ALTAR.get(), blockModel("decoration/kitchen_god_altar"));
		horizontalBlock(YearEchoBlocks.CAISHEN_STATUE.get(), blockModel("decoration/caishen_statue"));
		horizontalBlock(YearEchoBlocks.GUZHENG_STAND.get(), state ->
				blockModel(state.getValue(GuzhengStandBlock.HAS_GUZHENG) ? "decoration/guzheng_playing" : "decoration/guzheng_stand"));
		registerFixture(YearEchoBlocks.RED_LANTERN, "lantern_round");
		registerFixture(YearEchoBlocks.MEDIUM_RED_LANTERN, "lantern_round");
		registerFixture(YearEchoBlocks.LARGE_RED_LANTERN, "lantern_round");
		registerFixture(YearEchoBlocks.MEDIUM_FESTIVAL_LANTERN, "festival_lantern");
		registerFixture(YearEchoBlocks.LARGE_FESTIVAL_LANTERN, "festival_lantern");
		registerFixture(YearEchoBlocks.FESTIVAL_LANTERN, "festival_lantern");
		registerFixture(YearEchoBlocks.INCENSE_BURNER, "incense_burner");
		registerFixture(YearEchoBlocks.INCENSE, "sanzhuxiang");
	}

	private ModelFile blockModel(String path) {
		return models().getExistingFile(modLoc("block/" + path));
	}

	private void registerFixture(DeferredBlock<? extends Block> block, String particle) {
		var model = models().getBuilder("block/decoration/" + block.getId().getPath()).texture("particle", modLoc("block/decoration/" + particle));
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
		var texture = modLoc("block/firework/fuse_wire");
		return models().getBuilder("block/fuse_wire_" + part).ao(false)
				.texture("particle", texture).texture("wire", texture);
	}

	private void registerItemModels() {
		for (var item : YearEchoItems.ITEMS.getEntries()) {
			if (item == YearEchoItems.FIREWORK_SPARKLER) {
				continue;
			}
			String path = item.getId().getPath();
			if (item == YearEchoItems.INCENSE) {
				var lit = heldModel("sanzhuxiang_lit");
				heldModel(path).override().predicate(modLoc("lit"), 1.0F).model(lit).end();
				continue;
			}
			if (item == YearEchoItems.RED_ENVELOPE) {
				var sealed = itemModels().withExistingParent("red_envelope_sealed", mcLoc("item/generated"))
						.texture("layer0", modLoc("item/tradition/red_envelope_sealed"));
				itemModels().withExistingParent(path, mcLoc("item/generated"))
						.texture("layer0", modLoc("item/tradition/red_envelope_open"))
						.override().predicate(modLoc("sealed"), 1.0F).model(sealed).end();
			} else {
				if (item == YearEchoItems.OAK_ROCKET_CHAIR || item == YearEchoItems.BAMBOO_ROCKET_CHAIR) {
					rocketChairModel(path);
				} else {
				if (item == YearEchoItems.DUSTPAN || item == YearEchoItems.TRASH_BIN) {
						itemModels().withExistingParent(path, modLoc("block/tool/" + path));
					} else {
					if (item == YearEchoItems.WRITING_BRUSH) {
							itemModels().withExistingParent(path, modLoc("item/tool/writing_brush_handheld")).texture("layer0", modLoc("item/tool/" + path));
						} else {
							if (item == YearEchoItems.BROOM) {
								heldModel(path);
							} else {
							if (item == YearEchoItems.MEDIUM_RED_LANTERN || item == YearEchoItems.LARGE_RED_LANTERN) {
									itemModels().withExistingParent(path, modLoc("item/decoration/red_lantern"));
								} else {
								if (item == YearEchoItems.MEDIUM_FESTIVAL_LANTERN || item == YearEchoItems.LARGE_FESTIVAL_LANTERN) {
										itemModels().withExistingParent(path, modLoc("item/decoration/festival_lantern"));
									} else {
									if (item == YearEchoItems.GRAIN_SHOVEL || item == YearEchoItems.RED_LANTERN || item == YearEchoItems.FESTIVAL_LANTERN || item == YearEchoItems.INCENSE_BURNER) {
											itemModels().withExistingParent(path, modLoc("item/" + ModGeoResources.path(path)));
										} else {
											var texture = modLoc("item/" + ModGeoResources.path(path));
											itemModels().withExistingParent(path, mcLoc("item/generated"))
													.texture("layer0", itemModels().existingFileHelper.exists(texture, ModelProvider.TEXTURE) ? texture : modLoc(PLACEHOLDER));
										}
								}
							}
						}
					}
				}
			}
			}
		}
		var sparklerLit = heldModel("firework_sparkler_lit");
		heldModel(YearEchoItems.FIREWORK_SPARKLER.getId().getPath())
				.override()
				.predicate(modLoc("lit"), 1.0F)
				.model(sparklerLit)
				.end();
	}

	private void rocketChairModel(String name) {
		var models = itemModels();
		var texture = modLoc("item/" + ModGeoResources.path(name));
		var chair = models.nested().parent(models.getExistingFile(modLoc("item/firework/rocket_chair")))
				.texture("particle", texture);
		models.getBuilder(name).texture("particle", texture)
				.customLoader(SeparateTransformsModelBuilder::begin)
				.base(models.nested().parent(models.getExistingFile(mcLoc("item/generated"))).texture("layer0", texture))
				.perspective(ItemDisplayContext.GUI, chair)
				.perspective(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, chair)
				.perspective(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, chair)
				.perspective(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, chair)
				.perspective(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, chair)
				.end();
	}

	private ItemModelBuilder heldModel(String name) {
		var models = itemModels();
		String path = ModGeoResources.path(name);
		String icon = path.replace("decoration/sanzhuxiang", "decoration/incense");
		return models.getBuilder(name).guiLight(BlockModel.GuiLight.FRONT)
				.texture("particle", modLoc("item/" + icon))
				.customLoader(SeparateTransformsModelBuilder::begin)
				.base(models.nested().parent(models.getExistingFile(modLoc("item/" + path))))
				.perspective(ItemDisplayContext.GUI, models.nested().parent(models.getExistingFile(modLoc("item/gui/" + path))))
				.end();
	}
}
