package top.ctnstudio.yearecho.registry;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.LinkedHashMap;
import java.util.Map;

class CreativeCatalog {
	private static final Map<Item, Section> BY_ITEM = new LinkedHashMap<>();

	static {
		add(Section.FIREWORKS,
				YearEchoItems.FIRECRACKER_NORMAL.get(), YearEchoItems.FIRECRACKER_LARGE.get(), YearEchoItems.FIRECRACKER_MATCH.get(),
				YearEchoItems.FIRECRACKER_SNAP.get(), YearEchoItems.FIRECRACKER_TWO_STAGE.get(), YearEchoItems.FIRECRACKER_CHAIN.get(),
				YearEchoItems.BIG_RED_FIRECRACKER.get(), YearEchoItems.FIREWORK_TUBE_NORMAL.get(), YearEchoItems.FIREWORK_TUBE_LARGE.get(),
				YearEchoItems.FIREWORK_TUBE_LONG.get(), YearEchoItems.FIREWORK_SPARKLER.get(), YearEchoItems.SKY_MONKEY.get(), Items.FIREWORK_ROCKET,
				YearEchoItems.FIREWORK_RACK.get(), YearEchoItems.OAK_ROCKET_CHAIR.get(), YearEchoItems.BAMBOO_ROCKET_CHAIR.get(),
				YearEchoItems.FIREWORK_WORKBENCH.get(), YearEchoItems.GREEN_FUSE.get(),
				YearEchoItems.YELLOW_FUSE.get(), YearEchoItems.RED_FUSE.get(), YearEchoItems.WHITE_FUSE.get(), YearEchoItems.LIGHTER.get(),
				YearEchoItems.IRON_BASIN.get());
		add(Section.DECORATION,
				YearEchoItems.INCENSE_BURNER.get(), YearEchoItems.INCENSE.get(),
				YearEchoItems.RED_LANTERN.get(), YearEchoItems.MEDIUM_RED_LANTERN.get(), YearEchoItems.LARGE_RED_LANTERN.get(),
				YearEchoItems.FESTIVAL_LANTERN.get(), YearEchoItems.MEDIUM_FESTIVAL_LANTERN.get(), YearEchoItems.LARGE_FESTIVAL_LANTERN.get(),
				YearEchoItems.PAPER_CUT.get(), YearEchoItems.VERTICAL_COUPLET.get(), YearEchoItems.COUPLET_BANNER.get(),
				YearEchoItems.FU.get(), YearEchoItems.DIAMOND_PAINTING.get(), YearEchoItems.QIN_QIONG_PRINT.get(),
				YearEchoItems.YUCHI_GONG_PRINT.get(), YearEchoItems.ZHONG_KUI_PRINT.get(), YearEchoItems.CAISHEN_PRINT.get(),
				YearEchoItems.KITCHEN_GOD_ALTAR.get(), YearEchoItems.CAISHEN_STATUE.get(), YearEchoItems.GUZHENG_STAND.get());
		add(Section.FOOD,
				YearEchoItems.LABA_PORRIDGE.get(), YearEchoItems.LABA_GARLIC.get(), YearEchoItems.KITCHEN_GOD_CANDY.get(),
				YearEchoItems.DUMPLING.get(), YearEchoItems.CANDY.get(), YearEchoItems.RED_DATE.get(), YearEchoItems.TANGYUAN.get(),
				YearEchoItems.YUANXIAO.get(), YearEchoItems.GRANDMAS_PICKLED_GREENS.get(),
				YearEchoItems.BEIJING_SAUCE_PORK.get(), YearEchoItems.PINE_NUT_CORN.get(), YearEchoItems.GINGER_COLA.get(),
				YearEchoItems.BRAISED_LIONS_HEAD.get(), YearEchoItems.CANDIED_SWEET_POTATO.get(),
				YearEchoItems.LANGFANG_PORK_GARLIC_SCAPES.get(), YearEchoItems.BAODING_BRAISED_CHICKEN.get(),
				YearEchoItems.CRISPY_PORK.get(), YearEchoItems.JIANFU_PORK.get(), YearEchoItems.ROAST_CHICKEN.get(),
				YearEchoItems.WHOLE_FISH.get(), YearEchoItems.PORCELAIN_PLATE.get(), YearEchoItems.POON_CHOI.get(), YearEchoItems.RICE_CAKE.get());
		add(Section.OTHER,
				YearEchoItems.GRAIN_SHOVEL.get(), YearEchoItems.DUSTPAN.get(), YearEchoItems.TRASH_BIN.get(),
				YearEchoItems.BROOM.get(), YearEchoItems.FESTIVAL_GUIDE.get(), YearEchoItems.RED_PAPER.get(),
				YearEchoItems.WRITING_BRUSH.get(), YearEchoItems.GUZHENG.get(), YearEchoItems.DIZI.get(),
				YearEchoItems.SUONA.get(), YearEchoItems.ERHU.get(), YearEchoItems.DALUO.get(),
				YearEchoItems.XIAOLUO.get(), YearEchoItems.NAOBO.get(), YearEchoItems.SHEET_MUSIC.get(),
				YearEchoItems.ENSEMBLE_SCORE.get(), YearEchoItems.GOLDEN_SNAKE_SCORE.get(),
				YearEchoItems.RED_ENVELOPE.get(), YearEchoItems.COPPER_COIN.get(), YearEchoItems.GOLD_INGOT_SYCEE.get(),
				YearEchoItems.LUCKY_MONEY.get(), YearEchoItems.LION_DANCE_TOKEN.get(),
				YearEchoItems.LANTERN_RIDDLE.get(), YearEchoItems.IRON_FLOWER.get(), YearEchoItems.DRAGON_DANCE.get(),
				YearEchoItems.LION_DANCE.get());
	}

	static void display(CreativeModeTab.Output output) {
		for (Item item : BY_ITEM.keySet()) {
			if (item != Items.FIREWORK_ROCKET) {
				output.accept(item);
				continue;
			}
			for (int flight = 1; flight <= 3; flight++) {
				var rocket = new ItemStack(item);
				YearEchoCreativeModeTabs.setFlight(rocket, flight);
				output.accept(rocket);
			}
		}
	}

	private static void add(Section section, Item... items) {
		for (Item item : items) {
			if (BY_ITEM.putIfAbsent(item, section) != null) {
				throw new IllegalStateException("Duplicate creative item: " + item);
			}
		}
	}


	static boolean matches(ItemStack stack, Section section) {
		return BY_ITEM.getOrDefault(stack.getItem(), Section.OTHER) == section;
	}

	enum Section { FIREWORKS, DECORATION, FOOD, OTHER }
}
