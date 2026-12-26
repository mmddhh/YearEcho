package top.ctnstudio.yearecho.registry;

import top.ctnstudio.yearecho.common.item.instrument.InstrumentItem;
import top.ctnstudio.yearecho.common.item.instrument.SheetMusicItem;
import top.ctnstudio.yearecho.common.item.instrument.EnsembleScoreItem;
import top.ctnstudio.yearecho.common.music.GoldenSnakeScore;
import top.ctnstudio.yearecho.common.music.InstrumentType;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.world.block.decoration.ClusterLantern;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;
import top.ctnstudio.yearecho.world.item.firework.LongFireworkTubeItem;
import top.ctnstudio.yearecho.world.item.granular.GrainTool;
import top.ctnstudio.yearecho.world.item.festival.FestivalGuideItem;
import top.ctnstudio.yearecho.world.item.festival.FestivalPerformanceItem;
import top.ctnstudio.yearecho.world.item.festival.LanternRiddleItem;
import top.ctnstudio.yearecho.world.item.festival.RedEnvelopeItem;
import top.ctnstudio.yearecho.world.item.festival.ReunionFoodItem;
import top.ctnstudio.yearecho.world.item.festival.SkyMonkeyItem;
import top.ctnstudio.yearecho.world.item.firecracker.BigRedFirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerChainItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerPropItem;
import top.ctnstudio.yearecho.world.item.firecracker.IronBasinItem;
import top.ctnstudio.yearecho.world.item.firecracker.LargeFirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.LighterItem;
import top.ctnstudio.yearecho.world.item.firecracker.SnapCrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.world.item.firework.RocketChairItem;

public class YearEchoItems {
	public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YearEcho.MOD_ID);

	// 烟花爆竹直接注册为物品。放置后由实体处理碰撞和点火，无需同名方块。
	public static final DeferredItem<FirecrackerItem> FIRECRACKER_NORMAL =
			ITEMS.registerItem("firecracker_normal", FirecrackerItem::new);
	public static final DeferredItem<FirecrackerItem> FIRECRACKER_MATCH =
			ITEMS.registerItem("firecracker_match", FirecrackerItem::new);
	public static final DeferredItem<FirecrackerPropItem> FIRECRACKER_TWO_STAGE =
			ITEMS.registerItem("firecracker_two_stage", FirecrackerPropItem::new);
	public static final DeferredItem<SnapCrackerItem> FIRECRACKER_SNAP =
			ITEMS.register("firecracker_snap", () -> new SnapCrackerItem(new Item.Properties()));
	public static final DeferredItem<SparklerItem> FIREWORK_SPARKLER =
			ITEMS.register("firework_sparkler", () -> new SparklerItem(new Item.Properties()));
	public static final DeferredItem<FirecrackerPropItem> FIREWORK_TUBE_NORMAL =
			ITEMS.registerItem("firework_tube_normal", FirecrackerPropItem::new);
	public static final DeferredItem<FirecrackerPropItem> FIREWORK_TUBE_LARGE =
			ITEMS.registerItem("firework_tube_large", FirecrackerPropItem::new);
	public static final DeferredItem<IronBasinItem> IRON_BASIN = ITEMS.register(
			"iron_basin", () -> new IronBasinItem(new Item.Properties().stacksTo(64)));
	public static final DeferredItem<LighterItem> LIGHTER = ITEMS.register(
			"lighter",
			() -> new LighterItem(new Item.Properties()));
	public static final DeferredItem<FirecrackerChainItem> FIRECRACKER_CHAIN =
			ITEMS.registerItem("firecracker_chain", FirecrackerChainItem::new);
	public static final DeferredItem<BlockItem> GREEN_FUSE = ITEMS.registerSimpleBlockItem(YearEchoBlocks.GREEN_FUSE);
	public static final DeferredItem<BlockItem> YELLOW_FUSE = ITEMS.registerSimpleBlockItem(YearEchoBlocks.YELLOW_FUSE);
	public static final DeferredItem<BlockItem> RED_FUSE = ITEMS.registerSimpleBlockItem(YearEchoBlocks.RED_FUSE);
	public static final DeferredItem<BlockItem> WHITE_FUSE = ITEMS.registerSimpleBlockItem(YearEchoBlocks.WHITE_FUSE);

	public static final DeferredItem<FestivalGuideItem> FESTIVAL_GUIDE =
			ITEMS.register("festival_guide", () -> new FestivalGuideItem(new Item.Properties().stacksTo(1)));
	public static final DeferredItem<Item> LABA_PORRIDGE = ITEMS.register("laba_porridge", () -> new Item(
			new Item.Properties().stacksTo(16).food(new FoodProperties.Builder()
					.nutrition(6).saturationModifier(0.6F).alwaysEdible().usingConvertsTo(Items.BOWL).build())));
	public static final DeferredItem<Item> LABA_GARLIC = ITEMS.register("laba_garlic", () -> new Item(
			new Item.Properties().stacksTo(16).food(new FoodProperties.Builder()
					.nutrition(3).saturationModifier(0.3F).alwaysEdible().usingConvertsTo(Items.GLASS_BOTTLE).build())));
	public static final DeferredItem<Item> KITCHEN_GOD_CANDY =
			ITEMS.register("kitchen_god_candy", () -> new Item(new Item.Properties()));

	public static final DeferredItem<LargeFirecrackerItem> FIRECRACKER_LARGE =
			ITEMS.register("firecracker_large", () -> new LargeFirecrackerItem(new Item.Properties()));
	public static final DeferredItem<SkyMonkeyItem> SKY_MONKEY =
			ITEMS.register("sky_monkey", () -> new SkyMonkeyItem(new Item.Properties()));
	public static final DeferredItem<GrainTool> BROOM = ITEMS.register("broom", GrainTool::new);
	public static final DeferredItem<GrainTool> GRAIN_SHOVEL = ITEMS.register("grain_shovel", GrainTool::new);
	public static final DeferredItem<GrainTool> DUSTPAN = ITEMS.register("dustpan", GrainTool::new);
	public static final DeferredItem<BlockItem> TRASH_BIN = ITEMS.registerSimpleBlockItem(YearEchoBlocks.TRASH_BIN);
	public static final DeferredItem<Item> RED_PAPER = ITEMS.registerSimpleItem("red_paper");
	public static final DeferredItem<Item> WRITING_BRUSH = ITEMS.registerSimpleItem("writing_brush");
	public static final DeferredItem<InstrumentItem> GUZHENG = instrument(InstrumentType.GUZHENG);
	public static final DeferredItem<InstrumentItem> ERHU = instrument(InstrumentType.ERHU);
	public static final DeferredItem<InstrumentItem> XIAOLUO = instrument(InstrumentType.XIAOLUO);
	public static final DeferredItem<InstrumentItem> DIZI = instrument(InstrumentType.DIZI);
	public static final DeferredItem<InstrumentItem> SUONA = instrument(InstrumentType.SUONA);
	public static final DeferredItem<InstrumentItem> DALUO = instrument(InstrumentType.DALUO);
	public static final DeferredItem<InstrumentItem> NAOBO = instrument(InstrumentType.NAOBO);
	public static final DeferredItem<SheetMusicItem> SHEET_MUSIC = ITEMS.register("sheet_music", () -> new SheetMusicItem(new Item.Properties().stacksTo(1)));
	public static final DeferredItem<EnsembleScoreItem> GOLDEN_SNAKE_SCORE = ITEMS.register("golden_snake_score",
			() -> new EnsembleScoreItem(new Item.Properties().stacksTo(1), GoldenSnakeScore.create()));
	public static final DeferredItem<EnsembleScoreItem> ENSEMBLE_SCORE = ITEMS.register("ensemble_score", () -> new EnsembleScoreItem(new Item.Properties().stacksTo(1)));

	private static DeferredItem<InstrumentItem> instrument(InstrumentType type) {
		return ITEMS.register(type.id(), () -> new InstrumentItem(type, new Item.Properties().stacksTo(1)));
	}
	public static final DeferredItem<Item> DUMPLING = dish("dumpling", 5, 0.6F);
	public static final DeferredItem<Item> CANDY = dish("candy", 1, 0.1F);
	public static final DeferredItem<Item> RED_DATE = dish("red_date", 2, 0.3F);
	public static final DeferredItem<Item> TANGYUAN = dish("tangyuan", 6, 0.6F, Items.BOWL);
	public static final DeferredItem<Item> YUANXIAO = dish("yuanxiao", 6, 0.6F);
	public static final DeferredItem<Item> LANTERN_RIDDLE = ITEMS.register("lantern_riddle",
			() -> new LanternRiddleItem(new Item.Properties().stacksTo(1)));
	public static final DeferredItem<Item> IRON_FLOWER = ITEMS.register("iron_flower",
			() -> new FestivalPerformanceItem(new Item.Properties().stacksTo(1)));
	public static final DeferredItem<Item> DRAGON_DANCE = ITEMS.register("dragon_dance",
			() -> new FestivalPerformanceItem(new Item.Properties().stacksTo(1)));
	public static final DeferredItem<Item> LION_DANCE = ITEMS.register("lion_dance",
			() -> new FestivalPerformanceItem(new Item.Properties().stacksTo(1)));
	public static final DeferredItem<Item> RED_ENVELOPE = ITEMS.register("red_envelope", () -> new RedEnvelopeItem(new Item.Properties()));
	public static final DeferredItem<Item> COPPER_COIN = ITEMS.registerSimpleItem("copper_coin");
	public static final DeferredItem<Item> GOLD_INGOT_SYCEE = ITEMS.registerSimpleItem("gold_ingot_sycee");
	public static final DeferredItem<Item> LUCKY_MONEY = ITEMS.register("lucky_money", () -> new RedEnvelopeItem(new Item.Properties()));
	public static final DeferredItem<Item> LION_DANCE_TOKEN = ITEMS.registerSimpleItem("lion_dance_token");
	public static final DeferredItem<Item> GRANDMAS_PICKLED_GREENS = dish("grandmas_pickled_greens", 4, 0.5F, Items.BOWL);
	public static final DeferredItem<Item> BEIJING_SAUCE_PORK = dish("beijing_sauce_pork", 7, 0.8F);
	public static final DeferredItem<Item> PINE_NUT_CORN = dish("pine_nut_corn", 5, 0.5F);
	public static final DeferredItem<Item> GINGER_COLA = dish("ginger_cola", 3, 0.3F, Items.GLASS_BOTTLE);
	public static final DeferredItem<Item> BRAISED_LIONS_HEAD = dish("braised_lions_head", 8, 0.8F);
	public static final DeferredItem<Item> CANDIED_SWEET_POTATO = dish("candied_sweet_potato", 5, 0.5F);
	public static final DeferredItem<Item> LANGFANG_PORK_GARLIC_SCAPES = dish("langfang_pork_garlic_scapes", 7, 0.7F);
	public static final DeferredItem<Item> BAODING_BRAISED_CHICKEN = dish("baoding_braised_chicken", 8, 0.8F);
	public static final DeferredItem<Item> CRISPY_PORK = dish("crispy_pork", 6, 0.7F);
	public static final DeferredItem<Item> JIANFU_PORK = dish("jianfu_pork", 7, 0.8F);
	public static final DeferredItem<Item> ROAST_CHICKEN = dish("roast_chicken", 8, 0.8F);

	public static final DeferredItem<BlockItem> FIREWORK_RACK = ITEMS.registerSimpleBlockItem(YearEchoBlocks.FIREWORK_RACK);
	public static final DeferredItem<BlockItem> FIREWORK_WORKBENCH = ITEMS.registerSimpleBlockItem(YearEchoBlocks.FIREWORK_WORKBENCH);
	public static final DeferredItem<RocketChairItem> OAK_ROCKET_CHAIR =
			ITEMS.register("oak_rocket_chair", () -> new RocketChairItem(false));
	public static final DeferredItem<RocketChairItem> BAMBOO_ROCKET_CHAIR =
			ITEMS.register("bamboo_rocket_chair", () -> new RocketChairItem(true));
	public static final DeferredItem<LongFireworkTubeItem> FIREWORK_TUBE_LONG =
			ITEMS.register("firework_tube_long", () -> new LongFireworkTubeItem(new Item.Properties()));
	public static final DeferredItem<BigRedFirecrackerItem> BIG_RED_FIRECRACKER =
			ITEMS.registerItem("big_red_firecracker", BigRedFirecrackerItem::new, new Item.Properties().stacksTo(1));
	public static final DeferredItem<BlockItem> RED_LANTERN = ITEMS.registerSimpleBlockItem(YearEchoBlocks.RED_LANTERN);
	public static final DeferredItem<BlockItem> INCENSE_BURNER = ITEMS.registerSimpleBlockItem(YearEchoBlocks.INCENSE_BURNER);
	public static final DeferredItem<IncenseItem> INCENSE = ITEMS.register(
			YearEchoBlocks.INCENSE.getId().getPath(), () -> new IncenseItem(YearEchoBlocks.INCENSE.get(),
					new Item.Properties()));
	public static final DeferredItem<BlockItem> PAPER_CUT = ITEMS.registerSimpleBlockItem(YearEchoBlocks.PAPER_CUT);
	public static final DeferredItem<BlockItem> VERTICAL_COUPLET = paperItem(YearEchoBlocks.VERTICAL_COUPLET);
	public static final DeferredItem<BlockItem> COUPLET_BANNER = paperItem(YearEchoBlocks.COUPLET_BANNER);
	public static final DeferredItem<BlockItem> FU = paperItem(YearEchoBlocks.FU);
	public static final DeferredItem<BlockItem> DIAMOND_PAINTING = paperItem(YearEchoBlocks.DIAMOND_PAINTING);
	public static final DeferredItem<BlockItem> QIN_QIONG_PRINT = paperItem(YearEchoBlocks.QIN_QIONG_PRINT);
	public static final DeferredItem<BlockItem> YUCHI_GONG_PRINT = paperItem(YearEchoBlocks.YUCHI_GONG_PRINT);
	public static final DeferredItem<BlockItem> ZHONG_KUI_PRINT = paperItem(YearEchoBlocks.ZHONG_KUI_PRINT);
	public static final DeferredItem<BlockItem> CAISHEN_PRINT = paperItem(YearEchoBlocks.CAISHEN_PRINT);
	public static final DeferredItem<BlockItem> PORCELAIN_PLATE = ITEMS.registerSimpleBlockItem(YearEchoBlocks.PORCELAIN_PLATE);
	public static final DeferredItem<BlockItem> WHOLE_FISH = ITEMS.registerSimpleBlockItem(YearEchoBlocks.WHOLE_FISH);
	public static final DeferredItem<BlockItem> POON_CHOI = ITEMS.registerSimpleBlockItem(YearEchoBlocks.POON_CHOI);
	public static final DeferredItem<BlockItem> RICE_CAKE = ITEMS.registerSimpleBlockItem(YearEchoBlocks.RICE_CAKE);
	public static final DeferredItem<BlockItem> KITCHEN_GOD_ALTAR = ITEMS.registerSimpleBlockItem(YearEchoBlocks.KITCHEN_GOD_ALTAR);
	public static final DeferredItem<BlockItem> CAISHEN_STATUE = ITEMS.registerSimpleBlockItem(YearEchoBlocks.CAISHEN_STATUE);
	public static final DeferredItem<BlockItem> GUZHENG_STAND = ITEMS.registerSimpleBlockItem(YearEchoBlocks.GUZHENG_STAND);
	public static final DeferredItem<BlockItem> FESTIVAL_LANTERN = ITEMS.registerSimpleBlockItem(YearEchoBlocks.FESTIVAL_LANTERN);
	public static final DeferredItem<BlockItem> MEDIUM_RED_LANTERN = lanternItem(YearEchoBlocks.MEDIUM_RED_LANTERN);
	public static final DeferredItem<BlockItem> LARGE_RED_LANTERN = lanternItem(YearEchoBlocks.LARGE_RED_LANTERN);
	public static final DeferredItem<BlockItem> MEDIUM_FESTIVAL_LANTERN = lanternItem(YearEchoBlocks.MEDIUM_FESTIVAL_LANTERN);
	public static final DeferredItem<BlockItem> LARGE_FESTIVAL_LANTERN = lanternItem(YearEchoBlocks.LARGE_FESTIVAL_LANTERN);

	private static DeferredItem<Item> dish(String name, int nutrition, float saturation) {
		return dish(name, nutrition, saturation, null);
	}

	private static DeferredItem<Item> dish(String name, int nutrition, float saturation, @Nullable Item container) {
		return ITEMS.register(name, () -> {
			var food = new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible();
			var properties = new Item.Properties().stacksTo(16);
			if (container != null) {
				food.usingConvertsTo(container);
			}
			return new ReunionFoodItem(properties.food(food.build()));
		});
	}

	private static DeferredItem<BlockItem> lanternItem(DeferredBlock<? extends Block> block) {
		return ITEMS.register(block.getId().getPath(), () -> new ClusterLantern.Placement(block.get(), new Item.Properties()));
	}

	private static DeferredItem<BlockItem> paperItem(DeferredBlock<? extends Block> block) {
		return ITEMS.register(block.getId().getPath(), () -> new PaperItem(block.get(), new Item.Properties()));
	}

}
