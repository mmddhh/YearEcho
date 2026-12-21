package top.ctnstudio.yearecho.util.firecracker;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;

public final class FirecrackerWaterproof {

	public static final String COATED_TOOLTIP = "tooltip.yearecho.firecracker.honeycomb_waterproof";
	public static final String COATING_HINT = "tooltip.yearecho.firecracker.coating_hint";

	public static boolean isWaterproof(ItemStack stack) {
		return hasCoating(stack);
	}

	public static boolean canCoat(ItemStack stack) {
		return stack.is(YearEchoItemTags.WAXABLE_ITEMS);
	}

	public static boolean hasCoating(ItemStack stack) {
		return canCoat(stack) && Boolean.TRUE.equals(stack.get(YearEchoDataComponents.HONEYCOMB_WATERPROOF.get()));
	}

	public static ItemStack applyCoating(ItemStack stack) {
		if (!canCoat(stack)) {
			return stack;
		}
		ItemStack coated = stack.copyWithCount(1);
		coated.set(YearEchoDataComponents.HONEYCOMB_WATERPROOF.get(), true);
		return coated;
	}

	public static ItemStack removeCoating(ItemStack stack) {
		ItemStack uncoated = stack.copyWithCount(1);
		uncoated.remove(YearEchoDataComponents.HONEYCOMB_WATERPROOF.get());
		return uncoated;
	}

	public static boolean isUnwaxTool(ItemStack stack) {
		return stack.is(ItemTags.AXES) || stack.canPerformAction(ItemAbilities.AXE_WAX_OFF);
	}
}
