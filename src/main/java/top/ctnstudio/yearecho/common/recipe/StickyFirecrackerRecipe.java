package top.ctnstudio.yearecho.common.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoRecipeSerializers;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerAdhesion;

public class StickyFirecrackerRecipe extends CustomRecipe {
	public StickyFirecrackerRecipe(CraftingBookCategory category) {
		super(category);
	}

	private static ItemStack target(CraftingInput input) {
		ItemStack target = ItemStack.EMPTY;
		boolean hasSlime = false;
		for (int slot = 0; slot < input.size(); slot++) {
			ItemStack stack = input.getItem(slot);
			if (stack.isEmpty()) {
				continue;
			}
			if (!hasSlime && stack.is(Tags.Items.SLIME_BALLS)) {
				hasSlime = true;
			} else {
				if (target.isEmpty() && stack.is(YearEchoItemTags.STICKY_TARGETS) && !FirecrackerAdhesion.isSticky(stack)) {
					target = stack;
				} else {
					return ItemStack.EMPTY;
				}
			}
		}
		return hasSlime ? target : ItemStack.EMPTY;
	}

	@Override
	public boolean matches(CraftingInput input, @NotNull Level level) {
		return !target(input).isEmpty();
	}

	@Override
	public @NotNull ItemStack assemble(CraftingInput input, HolderLookup.@NotNull Provider registries) {
		return FirecrackerAdhesion.apply(target(input));
	}

	@Override
	public boolean canCraftInDimensions(int width, int height) {
		return width * height >= 2;
	}

	@Override
	public @NotNull RecipeSerializer<?> getSerializer() {
		return YearEchoRecipeSerializers.STICKY_FIRECRACKER.get();
	}
}
