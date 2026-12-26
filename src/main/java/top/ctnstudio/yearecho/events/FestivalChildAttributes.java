package top.ctnstudio.yearecho.events;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

public class FestivalChildAttributes {
	public static void register(EntityAttributeCreationEvent event) {
		event.put(YearEchoEntityTypes.FESTIVAL_CHILD.get(), Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, 0.25).build());
	}
}
