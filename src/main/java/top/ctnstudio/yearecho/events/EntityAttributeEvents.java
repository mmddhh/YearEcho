package top.ctnstudio.yearecho.events;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.festival.Caishen;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class EntityAttributeEvents {
	@SubscribeEvent
	public static void attributes(EntityAttributeCreationEvent event) {
		FestivalChildAttributes.register(event);
		event.put(YearEchoEntityTypes.CAISHEN.get(), Caishen.attributes().build());
		NianAttributes.register(event);
	}
}
