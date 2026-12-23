package top.ctnstudio.yearecho.events;

import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

public class NianAttributes {
	public static void register(EntityAttributeCreationEvent event) {
		event.put(YearEchoEntityTypes.NIAN_BEAST.get(), NianBeast.attributes().build());
	}
}
