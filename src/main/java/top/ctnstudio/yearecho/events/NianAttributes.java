package top.ctnstudio.yearecho.events;

import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

public final class NianAttributes {
	private NianAttributes() {
	}

	public static void register(EntityAttributeCreationEvent event) {
		event.put(YearEchoEntityTypes.NIAN_BEAST.get(), NianBeast.attributes().build());
	}
}
