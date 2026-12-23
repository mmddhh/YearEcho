package top.ctnstudio.yearecho.common.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoRecipeSerializers;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;

public class UnwaxingRecipe extends CustomRecipe {
	public UnwaxingRecipe(CraftingBookCategory category) {
		super(category);
	}

	private static ItemStack findTarget(CraftingInput input) {
		if (input.ingredientCount() != 2) {
			return ItemStack.EMPTY;
		}
		ItemStack target = ItemStack.EMPTY;
		boolean hasTool = false;
		for (int slot = 0; slot < input.size(); slot++) {
			ItemStack stack = input.getItem(slot);
			if (stack.is(YearEchoItemTags.UNWAXABLE_ITEMS) && FirecrackerWaterproof.hasCoating(stack)) {
				target = stack;
			} else {
				if (FirecrackerWaterproof.isUnwaxTool(stack)) {
					hasTool = true;
				}
			}
		}
		return hasTool ? target : ItemStack.EMPTY;
	}

	@Override
	public boolean matches(@NotNull CraftingInput input, @NotNull Level level) {
		return !findTarget(input).isEmpty();
	}

	@Override
	public @NotNull ItemStack assemble(@NotNull CraftingInput input, HolderLookup.@NotNull Provider registries) {
		ItemStack target = findTarget(input);
		return target.isEmpty() ? ItemStack.EMPTY : FirecrackerWaterproof.removeCoating(target);
	}

	@Override
	public @NotNull NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
		NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
		for (int slot = 0; slot < input.size(); slot++) {
			ItemStack stack = input.getItem(slot);
			if (!(stack.is(YearEchoItemTags.UNWAXABLE_ITEMS) && FirecrackerWaterproof.hasCoating(stack))
					&& FirecrackerWaterproof.isUnwaxTool(stack)) {
				ItemStack tool = stack.copyWithCount(1);
				if (!tool.isDamageableItem()) {
					remaining.set(slot, tool);
				} else {
					if (tool.getDamageValue() + 1 < tool.getMaxDamage()) {
						tool.setDamageValue(tool.getDamageValue() + 1);
						remaining.set(slot, tool);
					}
				}
			}
		}
		return remaining;
	}

	@Override
	public boolean canCraftInDimensions(int width, int height) {
		return width * height >= 2;
	}

	@Override
	public @NotNull RecipeSerializer<?> getSerializer() {
		return YearEchoRecipeSerializers.UNWAXING.get();
	}
}
