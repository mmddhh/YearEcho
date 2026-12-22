package top.ctnstudio.yearecho.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.registry.YearEchoCreativeModeTabs;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Collections;
import java.util.List;

@GameTestHolder
@PrefixGameTestTemplate(false)
public final class RocketChairGameTests {
	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void recoveryAndTabOrder(GameTestHelper helper) {
		var level = helper.getLevel();
		for (boolean bamboo : List.of(false, true)) {
			var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), level);
			chair.place(bamboo, 65.25F);
			var stack = chair.recoveryStack();
			helper.assertTrue(stack.is(bamboo ? YearEchoItems.BAMBOO_ROCKET_CHAIR.get() : YearEchoItems.OAK_ROCKET_CHAIR.get())
					&& stack.get(YearEchoDataComponents.ROCKET_CHAIR_FUEL.get()) == 65.25F, "Chair lost material or fuel");
		}
		var tab = YearEchoCreativeModeTabs.MAIN.get();
		tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess()));
		var items = tab.getDisplayItems().stream().map(ItemStack::getItem).toList();
		helper.assertTrue(Collections.indexOfSubList(items, List.of(YearEchoItems.RED_LANTERN.get(), YearEchoItems.MEDIUM_RED_LANTERN.get(),
				YearEchoItems.LARGE_RED_LANTERN.get(), YearEchoItems.FESTIVAL_LANTERN.get(), YearEchoItems.MEDIUM_FESTIVAL_LANTERN.get(),
				YearEchoItems.LARGE_FESTIVAL_LANTERN.get())) >= 0, "Lantern families out of order");
		helper.assertTrue(Collections.indexOfSubList(items, List.of(YearEchoItems.FIREWORK_RACK.get(), YearEchoItems.OAK_ROCKET_CHAIR.get(),
				YearEchoItems.BAMBOO_ROCKET_CHAIR.get())) >= 0, "Missing chairs beside firework rack");
		helper.succeed();
	}
}
