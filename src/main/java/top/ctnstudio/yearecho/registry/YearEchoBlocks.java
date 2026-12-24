package top.ctnstudio.yearecho.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.world.block.festival.CaishenStatueBlock;
import top.ctnstudio.yearecho.world.block.festival.FeastBlock;
import top.ctnstudio.yearecho.world.block.festival.GuzhengStandBlock;
import top.ctnstudio.yearecho.world.block.festival.PorcelainPlateBlock;
import top.ctnstudio.yearecho.world.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.world.block.decoration.ClusterLantern;
import top.ctnstudio.yearecho.world.block.decoration.DoorPrintBlock;
import top.ctnstudio.yearecho.world.block.decoration.FestivalFixture;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;
import top.ctnstudio.yearecho.world.block.decoration.WindowCutout;
import top.ctnstudio.yearecho.world.block.firework.ShowBlock;
import top.ctnstudio.yearecho.world.block.granular.GrainBlock;
import top.ctnstudio.yearecho.world.block.granular.TrashBinBlock;

public class YearEchoBlocks {
	public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YearEcho.MOD_ID);
	public static final DeferredBlock<GrainBlock> DUSTPAN = BLOCKS.register("dustpan", () ->
			new GrainBlock(BlockBehaviour.Properties.of().strength(.6f).noCollission().sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)));
	public static final DeferredBlock<TrashBinBlock> TRASH_BIN = BLOCKS.register("trash_bin", () ->
			new TrashBinBlock(BlockBehaviour.Properties.of().strength(1.5f).noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)));

	public static final DeferredBlock<ShowBlock> FIREWORK_RACK = BLOCKS.register(
			"firework_rack", () -> new ShowBlock(BlockBehaviour.Properties.of().strength(1.5F).noOcclusion().sound(SoundType.WOOD)));
	public static final DeferredBlock<ShowBlock> FIREWORK_WORKBENCH = BLOCKS.register(
			"firework_workbench", () -> new ShowBlock(BlockBehaviour.Properties.of().strength(1.5F).noOcclusion().sound(SoundType.WOOD)));

	public static final DeferredBlock<FuseWireBlock> GREEN_FUSE = BLOCKS.register(
			"green_fuse", () -> new FuseWireBlock(fuseProperties(), FuseWireBlock.Tier.GREEN));
	public static final DeferredBlock<FuseWireBlock> YELLOW_FUSE = BLOCKS.register(
			"yellow_fuse", () -> new FuseWireBlock(fuseProperties(), FuseWireBlock.Tier.YELLOW));
	public static final DeferredBlock<FuseWireBlock> RED_FUSE = BLOCKS.register(
			"red_fuse", () -> new FuseWireBlock(fuseProperties(), FuseWireBlock.Tier.RED));
	public static final DeferredBlock<FuseWireBlock> WHITE_FUSE = BLOCKS.register(
			"white_fuse", () -> new FuseWireBlock(fuseProperties(), FuseWireBlock.Tier.WHITE));

	public static final DeferredBlock<FestivalFixture.Lantern> RED_LANTERN = BLOCKS.register(
			"red_lantern", () -> new FestivalFixture.Lantern(fuseProperties()
					.lightLevel(FestivalFixture::light)));
	public static final DeferredBlock<FestivalFixture.Lantern> FESTIVAL_LANTERN = BLOCKS.register(
			"festival_lantern", () -> new FestivalFixture.Lantern(fuseProperties()
					.lightLevel(FestivalFixture::light)));
	public static final DeferredBlock<ClusterLantern.Medium> MEDIUM_RED_LANTERN = BLOCKS.register(
			"medium_red_lantern", () -> new ClusterLantern.Medium(fuseProperties().pushReaction(PushReaction.BLOCK)
					.lightLevel(FestivalFixture::light)));
	public static final DeferredBlock<ClusterLantern.Large> LARGE_RED_LANTERN = BLOCKS.register(
			"large_red_lantern", () -> new ClusterLantern.Large(fuseProperties().pushReaction(PushReaction.BLOCK)
					.lightLevel(FestivalFixture::light)));
	public static final DeferredBlock<ClusterLantern.Medium> MEDIUM_FESTIVAL_LANTERN = BLOCKS.register(
			"medium_festival_lantern", () -> new ClusterLantern.Medium(fuseProperties().pushReaction(PushReaction.BLOCK)
					.lightLevel(FestivalFixture::light)));
	public static final DeferredBlock<ClusterLantern.Large> LARGE_FESTIVAL_LANTERN = BLOCKS.register(
			"large_festival_lantern", () -> new ClusterLantern.Large(fuseProperties().pushReaction(PushReaction.BLOCK)
					.lightLevel(FestivalFixture::light)));
	public static final DeferredBlock<FestivalFixture.Burner> INCENSE_BURNER = BLOCKS.register(
			"incense_burner", () -> new FestivalFixture.Burner(blockProperties(0.5F, SoundType.STONE)
					.lightLevel(FestivalFixture::light)));
	public static final DeferredBlock<FestivalFixture.Stick> INCENSE = BLOCKS.register(
			"sanzhuxiang", () -> new FestivalFixture.Stick(fuseProperties()
					.lightLevel(FestivalFixture::light)));

	public static final DeferredBlock<WindowCutout> PAPER_CUT = BLOCKS.register(
			"paper_cut", () -> new WindowCutout(fuseProperties().dynamicShape()));
	public static final DeferredBlock<PaperBlock> VERTICAL_COUPLET = BLOCKS.register(
			"vertical_couplet", () -> new PaperBlock.Strip(fuseProperties().dynamicShape()));
	public static final DeferredBlock<PaperBlock> COUPLET_BANNER = BLOCKS.register(
			"couplet_banner", () -> new PaperBlock.Strip(fuseProperties().dynamicShape()));
	public static final DeferredBlock<PaperBlock> FU = BLOCKS.register(
			"fu", () -> new PaperBlock(fuseProperties().dynamicShape()));
	public static final DeferredBlock<PaperBlock> DIAMOND_PAINTING = BLOCKS.register(
			"diamond_painting", () -> new PaperBlock(fuseProperties().dynamicShape()));
	public static final DeferredBlock<DoorPrintBlock> QIN_QIONG_PRINT = BLOCKS.register(
			"qin_qiong_print", () -> new DoorPrintBlock(fuseProperties().dynamicShape()));
	public static final DeferredBlock<DoorPrintBlock> YUCHI_GONG_PRINT = BLOCKS.register(
			"yuchi_gong_print", () -> new DoorPrintBlock(fuseProperties().dynamicShape()));
	public static final DeferredBlock<DoorPrintBlock> ZHONG_KUI_PRINT = BLOCKS.register(
			"zhong_kui_print", () -> new DoorPrintBlock(fuseProperties().dynamicShape()));
	public static final DeferredBlock<DoorPrintBlock> CAISHEN_PRINT = BLOCKS.register(
			"caishen_print", () -> new DoorPrintBlock.Caishen(fuseProperties().dynamicShape()));
	public static final DeferredBlock<Block> PORCELAIN_PLATE = BLOCKS.register("porcelain_plate",
			() -> new PorcelainPlateBlock(blockProperties(0.2F, SoundType.GLASS)
					.pushReaction(PushReaction.DESTROY)));
	public static final DeferredBlock<Block> WHOLE_FISH = feast("whole_fish");
	public static final DeferredBlock<Block> POON_CHOI = feast("poon_choi");
	public static final DeferredBlock<Block> RICE_CAKE = feast("rice_cake");
	public static final DeferredBlock<Block> KITCHEN_GOD_ALTAR = BLOCKS.register("kitchen_god_altar",
			() -> new Block(BlockBehaviour.Properties.of()
					.strength(0.3F)
					.noOcclusion()));
	public static final DeferredBlock<CaishenStatueBlock> CAISHEN_STATUE = BLOCKS.register("caishen_statue", () ->
			new CaishenStatueBlock(BlockBehaviour.Properties.of().strength(2).noOcclusion().sound(SoundType.STONE)));
	public static final DeferredBlock<GuzhengStandBlock> GUZHENG_STAND = BLOCKS.register("guzheng_stand", () ->
			new GuzhengStandBlock(BlockBehaviour.Properties.of().strength(1.5F).noOcclusion().sound(SoundType.WOOD)));

	private static DeferredBlock<Block> feast(String name) {
		return BLOCKS.register(name, () -> new FeastBlock(blockProperties(0.3F, SoundType.WOOD)
				.pushReaction(PushReaction.DESTROY)));
	}

	private static BlockBehaviour.Properties blockProperties(float strength, SoundType sound) {
		return BlockBehaviour.Properties.of()
				.strength(strength)
				.sound(sound)
				.noOcclusion();
	}

	private static BlockBehaviour.Properties fuseProperties() {
		return BlockBehaviour.Properties.of()
				.noCollission()
				.instabreak()
				.sound(SoundType.WOOL)
				.noOcclusion();
	}
}
