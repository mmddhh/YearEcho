package top.ctnstudio.yearecho.events;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class NianAttributes {
	private NianAttributes() {
	}

	@SubscribeEvent
	public static void register(EntityAttributeCreationEvent event) {
		event.put(YearEchoEntityTypes.NIAN_BEAST.get(), NianBeast.attributes().build());
	}
}
