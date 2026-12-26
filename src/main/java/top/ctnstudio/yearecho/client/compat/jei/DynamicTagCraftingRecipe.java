package top.ctnstudio.yearecho.client.compat.jei;

import net.minecraft.core.NonNullList;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import java.util.List;

public class DynamicTagCraftingRecipe extends ShapelessRecipe {
	private final Mode mode;
	private final TagKey<Item> targetTag;

	public DynamicTagCraftingRecipe(Mode mode, TagKey<Item> targetTag, List<Ingredient> ingredients) {
		super("", CraftingBookCategory.MISC, ItemStack.EMPTY,
				NonNullList.of(Ingredient.EMPTY, ingredients.toArray(Ingredient[]::new)));
		this.mode = mode;
		this.targetTag = targetTag;
	}

	public Mode mode() {
		return mode;
	}

	public TagKey<Item> targetTag() {
		return targetTag;
	}

	public enum Mode {
		STICKY,
		WAX,
		UNWAX
	}
}
