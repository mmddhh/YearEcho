package top.ctnstudio.yearecho.common.item.firecracker;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainTool;

import java.util.List;

public class IronBasinItem extends GrainTool {
	public IronBasinItem(Item.Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
	}

	@Override
	@Nullable
	public EquipmentSlot getEquipmentSlot(@NotNull ItemStack stack) {
		return EquipmentSlot.HEAD;
	}
}
