package top.ctnstudio.yearecho.events;

import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.item.firecracker.IronBasinItem;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public class BasinEquipmentEvents {
	private static final AttributeModifier HEAD_ARMOR = new AttributeModifier(
			YearEcho.id("basin_head_armor"), 1, AttributeModifier.Operation.ADD_VALUE);

	@SubscribeEvent
	public static void headArmor(ItemAttributeModifierEvent event) {
		var stack = event.getItemStack();
		if (stack.getItem() instanceof IronBasinItem || stack.is(Items.BUCKET)) {
			event.addModifier(Attributes.ARMOR, HEAD_ARMOR, EquipmentSlotGroup.HEAD);
		}
	}
}
