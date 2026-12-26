package top.ctnstudio.yearecho.client.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;

public class WorldWaxingCategory extends AbstractRecipeCategory<WorldWaxingRecipe> {
	public static final RecipeType<WorldWaxingRecipe> RECIPE_TYPE =
			RecipeType.create(YearEcho.MOD_ID, "world_waxing", WorldWaxingRecipe.class);
	public static final String TITLE_KEY = "jei.yearecho.world_waxing";
	public static final String WAX_HINT_KEY = "jei.yearecho.world_waxing.wax_hint";
	public static final String UNWAX_HINT_KEY = "jei.yearecho.world_waxing.unwax_hint";

	public WorldWaxingCategory(IGuiHelper guiHelper) {
		super(RECIPE_TYPE, Component.translatable(TITLE_KEY),
				guiHelper.createDrawableItemStack(new ItemStack(Items.HONEYCOMB)), 150, 48);
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, WorldWaxingRecipe recipe, @NotNull IFocusGroup focuses) {
		var targetSlot = builder.addInputSlot(16, 6).setStandardSlotBackground().addItemStacks(recipe.targets());
		builder.addInputSlot(58, 6).setStandardSlotBackground().addIngredients(recipe.tool());
		var resultSlot = builder.addOutputSlot(116, 6).setOutputSlotBackground()
				.addItemStacks(recipe.resultItems());
		builder.createFocusLink(targetSlot, resultSlot);
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, WorldWaxingRecipe recipe, @NotNull IFocusGroup focuses) {
		builder.addRecipePlusSign().setPosition(39, 8);
		builder.addRecipeArrow().setPosition(83, 6);
		builder.addText(Component.translatable(recipe.hintKey()), getWidth() - 8, 18)
				.setPosition(4, 24).setLineSpacing(0).setColor(0xFF555555);
	}
}
