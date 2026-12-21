package top.ctnstudio.yearecho.client.festival;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import top.ctnstudio.yearecho.common.item.festival.FestivalGuideItem;
import top.ctnstudio.yearecho.network.clientbound.GuidePayload;

import java.util.ArrayList;
import java.util.List;

public final class FestivalBook {
	public static void open(GuidePayload guide) {
		int current = guide.page();
		var names = FestivalGuideItem.PAGES;
		if (current < 0 || current >= names.size()) {
			return;
		}
		List<Component> pages = new ArrayList<>();
		for (String name : names) {
			if (name.equals("reunion") && current < names.size() - 1) {
				break;
			}
			pages.add(Component.translatable("item.yearecho.festival_guide." + name));
		}
		var screen = new BookViewScreen(new BookViewScreen.BookAccess(pages));
		Minecraft.getInstance().setScreen(screen);
		screen.setPage(current);
	}
}
