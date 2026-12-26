package top.ctnstudio.yearecho;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import top.ctnstudio.yearecho.client.granular.GrainConfig;

@Mod(value = YearEcho.MOD_ID, dist = Dist.CLIENT)
public class YearEchoClient {
	public YearEchoClient(ModContainer container, IEventBus modBus) {
		GrainConfig.registerListeners(modBus);
		container.registerConfig(ModConfig.Type.CLIENT, GrainConfig.SPEC);
		container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
	}
}
