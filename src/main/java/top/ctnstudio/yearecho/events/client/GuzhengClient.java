package top.ctnstudio.yearecho.events.client;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import top.ctnstudio.yearecho.client.festival.GuzhengScreen;
import top.ctnstudio.yearecho.registry.GuzhengMenus;

public class GuzhengClient {
	public static void register(RegisterMenuScreensEvent event) {
		event.register(GuzhengMenus.GUZHENG.get(), GuzhengScreen::new);
	}
}
