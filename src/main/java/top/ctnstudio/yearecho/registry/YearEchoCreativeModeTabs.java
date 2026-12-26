package top.ctnstudio.yearecho.registry;

import net.minecraft.world.item.Items;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.api.creative.CreativeTabLayout;

import java.util.LinkedHashMap;
import java.util.Map;

public final class YearEchoCreativeModeTabs {
	public static final String TITLE_KEY = "itemGroup.yearecho.main";

	private static final DeferredRegister<CreativeModeTab> TABS =
			DeferredRegister.create(Registries.CREATIVE_MODE_TAB, YearEcho.MOD_ID);

	public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () ->
			CreativeModeTab.builder()
					.title(Component.translatable(TITLE_KEY))
					.icon(() -> YearEchoItems.FIRECRACKER_NORMAL.get().getDefaultInstance())
					.displayItems((parameters, output) -> Entries.BY_ITEM.keySet().forEach(output::accept))
					.build());

	public static void register(IEventBus bus) {
		TABS.register(bus);
		var layout = CreativeTabLayout.builder().toggleFilters();
		for (Section section : Section.values()) {
			var label = Component.translatable(section.titleKey);
			layout.filter(label, label, stack -> Entries.BY_ITEM.getOrDefault(stack.getItem(), Section.OTHER) == section);
		}
		var fireworks = YearEcho.id("fireworks");
		layout.group(fireworks, Component.translatable("creative.yearecho.group.fireworks"), 0, null, false,
				stack -> stack.is(YearEchoItemTags.FIREWORKS));
		layout.childGroup(fireworks, YearEcho.id("firecrackers"), Component.translatable("creative.yearecho.group.firecrackers"),
				1, false, stack -> stack.is(YearEchoItemTags.FIRECRACKERS));
		layout.childGroup(fireworks, YearEcho.id("tubes"), Component.translatable("creative.yearecho.group.tubes"),
				2, false, stack -> stack.is(YearEchoItemTags.FIREWORK_TUBES));
		layout.group(YearEcho.id("lanterns"), Component.translatable("creative.yearecho.group.lanterns"), 3, null, false,
				stack -> stack.is(YearEchoItemTags.LANTERNS));
		CreativeTabLayout.register(MAIN.getKey(), layout.build());
	}

	private enum Section {
		FIREWORKS("creative.yearecho.filter.fireworks"),
		FOOD("creative.yearecho.filter.food"),
		DECORATION("creative.yearecho.filter.decoration"),
		OTHER(CreativeTabLayout.OTHER_TITLE_KEY);

		private final String titleKey;

		Section(String titleKey) {
			this.titleKey = titleKey;
		}
	}

	private static final class Entries {
		private static final Map<Item, Section> BY_ITEM = new LinkedHashMap<>();

		static {
			add(Section.FIREWORKS,
					YearEchoItems.FIRECRACKER_NORMAL.get(), YearEchoItems.FIRECRACKER_LARGE.get(), YearEchoItems.FIRECRACKER_MATCH.get(),
					YearEchoItems.FIRECRACKER_SNAP.get(), YearEchoItems.FIRECRACKER_TWO_STAGE.get(), YearEchoItems.FIRECRACKER_CHAIN.get(),
					YearEchoItems.FIRECRACKER_BIG_RED.get(), YearEchoItems.FIREWORK_TUBE_NORMAL.get(), YearEchoItems.FIREWORK_TUBE_LARGE.get(),
					YearEchoItems.FIREWORK_TUBE_LONG.get(), YearEchoItems.FIREWORK_SPARKLER.get(), Items.FIREWORK_ROCKET,
					YearEchoItems.FIREWORK_RACK.get(), YearEchoItems.FIREWORK_WORKBENCH.get(), YearEchoItems.GREEN_FUSE.get(),
					YearEchoItems.YELLOW_FUSE.get(), YearEchoItems.RED_FUSE.get(), YearEchoItems.WHITE_FUSE.get(), YearEchoItems.LIGHTER.get());
			add(Section.FOOD,
					YearEchoItems.LABA_PORRIDGE.get(), YearEchoItems.LABA_GARLIC.get(), YearEchoItems.KITCHEN_GOD_CANDY.get(),
					YearEchoItems.DUMPLING.get(), YearEchoItems.CANDY.get(), YearEchoItems.RED_DATE.get(), YearEchoItems.TANGYUAN.get(),
					YearEchoItems.YUANXIAO.get(), YearEchoItems.GRANDMAS_PICKLED_GREENS.get(),
					YearEchoItems.BEIJING_SAUCE_PORK.get(), YearEchoItems.PINE_NUT_CORN.get(), YearEchoItems.GINGER_COLA.get(),
					YearEchoItems.BRAISED_LIONS_HEAD.get(), YearEchoItems.CANDIED_SWEET_POTATO.get(),
					YearEchoItems.LANGFANG_PORK_GARLIC_SCAPES.get(), YearEchoItems.BAODING_BRAISED_CHICKEN.get(),
					YearEchoItems.CRISPY_PORK.get(), YearEchoItems.JIANFU_PORK.get(), YearEchoItems.ROAST_CHICKEN.get(),
					YearEchoItems.WHOLE_FISH.get(), YearEchoItems.POON_CHOI.get(), YearEchoItems.RICE_CAKE.get());
			add(Section.DECORATION,
					YearEchoItems.INCENSE_BURNER.get(), YearEchoItems.INCENSE.get(),
					YearEchoItems.RED_LANTERN.get(), YearEchoItems.FESTIVAL_LANTERN.get(),
					YearEchoItems.MEDIUM_RED_LANTERN.get(), YearEchoItems.LARGE_RED_LANTERN.get(),
					YearEchoItems.MEDIUM_FESTIVAL_LANTERN.get(), YearEchoItems.LARGE_FESTIVAL_LANTERN.get(), YearEchoItems.PAPER_CUT.get(),
					YearEchoItems.VERTICAL_COUPLET.get(), YearEchoItems.COUPLET_BANNER.get(),
					YearEchoItems.FU.get(), YearEchoItems.DIAMOND_PAINTING.get(), YearEchoItems.QIN_QIONG_PRINT.get(),
					YearEchoItems.YUCHI_GONG_PRINT.get(), YearEchoItems.ZHONG_KUI_PRINT.get(), YearEchoItems.CAISHEN_PRINT.get(),
					YearEchoItems.KITCHEN_GOD_ALTAR.get(), YearEchoItems.CAISHEN_STATUE.get(), YearEchoItems.GUZHENG_STAND.get());
			add(Section.OTHER,
					YearEchoItems.GRAIN_SHOVEL.get(), YearEchoItems.DUSTPAN.get(), YearEchoItems.TRASH_BIN.get(),
					YearEchoItems.IRON_BASIN.get(), YearEchoItems.BROOM.get(), YearEchoItems.FESTIVAL_GUIDE.get(), YearEchoItems.RED_PAPER.get(),
					YearEchoItems.WRITING_BRUSH.get(), YearEchoItems.GUZHENG.get(), YearEchoItems.DIZI.get(),
					YearEchoItems.ERHU.get(), YearEchoItems.XIAOLUO.get(), YearEchoItems.SUONA.get(), YearEchoItems.DALUO.get(), YearEchoItems.NAOBO.get(),
					YearEchoItems.SHEET_MUSIC.get(), YearEchoItems.ENSEMBLE_SCORE.get(), YearEchoItems.GOLDEN_SNAKE_SCORE.get(),
					YearEchoItems.RED_ENVELOPE.get(), YearEchoItems.COPPER_COIN.get(), YearEchoItems.GOLD_INGOT_SYCEE.get(),
					YearEchoItems.LUCKY_MONEY.get(), YearEchoItems.LION_DANCE_TOKEN.get(),
					YearEchoItems.LANTERN_RIDDLE.get(), YearEchoItems.IRON_FLOWER.get(), YearEchoItems.DRAGON_DANCE.get(),
					YearEchoItems.LION_DANCE.get(), YearEchoItems.SKY_MONKEY.get());
		}

		private static void add(Section section, Item... items) {
			for (Item item : items) {
				if (BY_ITEM.putIfAbsent(item, section) != null) {
					throw new IllegalStateException("Duplicate creative item: " + item);
				}
			}
		}
	}
}
