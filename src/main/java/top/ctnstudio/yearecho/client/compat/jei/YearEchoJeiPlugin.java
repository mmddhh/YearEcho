package top.ctnstudio.yearecho.client.compat.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerAdhesion;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

@JeiPlugin
public final class YearEchoJeiPlugin implements IModPlugin {

	private static void addDynamicRecipe(
			List<RecipeHolder<CraftingRecipe>> recipes,
			String path,
			DynamicTagCraftingRecipe.Mode mode,
			TagKey<Item> targetTag,
			Ingredient... ingredients) {
		if (taggedItems(targetTag).findAny().isEmpty()
				|| Arrays.stream(ingredients).skip(1).anyMatch(ingredient -> stacks(ingredient).isEmpty())) {
			return;
		}
		ResourceLocation id = YearEcho.id(path);
		recipes.add(new RecipeHolder<>(id, new DynamicTagCraftingRecipe(mode, targetTag, List.of(ingredients))));
	}

	private static List<ItemStack> stacks(Ingredient ingredient) {
		return Arrays.stream(ingredient.getItems()).filter(stack -> !stack.isEmpty()
				&& !stack.is(Items.BARRIER)).map(ItemStack::copy).toList();
	}

	private static List<Item> coatingItems() {
		return Stream.concat(taggedItems(YearEchoItemTags.WAXABLE_ITEMS), taggedItems(YearEchoItemTags.UNWAXABLE_ITEMS)).distinct().toList();
	}

	private static ItemStack displayTarget(DynamicTagCraftingRecipe.Mode mode, ItemStack source) {
		ItemStack stack = source.copy();
		if (mode == DynamicTagCraftingRecipe.Mode.UNWAX) {
			return FirecrackerWaterproof.applyCoating(stack);
		}
		return stack;
	}

	private static Stream<Item> taggedItems(TagKey<Item> tag) {
		return BuiltInRegistries.ITEM.getTag(tag).stream()
				.flatMap(HolderSet.ListBacked::stream)
				.map(Holder::value)
				.filter(item -> item != Items.AIR);
	}

	private static ItemStack dynamicResult(
			DynamicTagCraftingRecipe.Mode mode,
			ItemStack target) {
		return switch (mode) {
			case STICKY -> FirecrackerAdhesion.apply(target);
			case WAX -> FirecrackerWaterproof.applyCoating(target);
			case UNWAX -> FirecrackerWaterproof.removeCoating(target);
		};
	}

	private static String subtype(ItemStack stack) {
		boolean waxed = FirecrackerWaterproof.hasCoating(stack);
		if (FirecrackerAdhesion.isSticky(stack)) {
			return waxed ? "sticky_waxed" : "sticky";
		}
		return waxed ? "waxed" : "";
	}

	@Override
	public @NotNull ResourceLocation getPluginUid() {
		return YearEcho.id("jei_plugin");
	}

	@Override
	public void registerItemSubtypes(@NotNull ISubtypeRegistration registration) {
		ISubtypeInterpreter<ItemStack> interpreter = new ISubtypeInterpreter<>() {
			@Override
			public @Nullable Object getSubtypeData(@NotNull ItemStack ingredient, @NotNull UidContext context) {
				String type = subtype(ingredient);
				return type.isEmpty() ? null : type;
			}

			@Override
			public @NotNull String getLegacyStringSubtypeInfo(@NotNull ItemStack ingredient, @NotNull UidContext context) {
				return subtype(ingredient);
			}
		};
		for (Item item : coatingItems()) {
			registration.registerSubtypeInterpreter(item, interpreter);
		}
	}

	@Override
	public void registerExtraIngredients(IExtraIngredientRegistration registration) {
		registration.addExtraItemStacks(taggedItems(YearEchoItemTags.STICKY_TARGETS)
				.map(ItemStack::new).map(FirecrackerAdhesion::apply).toList());
		registration.addExtraItemStacks(coatingItems().stream()
				.map(ItemStack::new).map(FirecrackerWaterproof::applyCoating).toList());
	}

	@Override
	public void registerCategories(IRecipeCategoryRegistration registration) {
		registration.addRecipeCategories(new WorldWaxingCategory(registration.getJeiHelpers().getGuiHelper()));
	}

	@Override
	public void registerRecipes(IRecipeRegistration registration) {
		List<RecipeHolder<CraftingRecipe>> craftingRecipes = new ArrayList<>();
		addDynamicRecipe(craftingRecipes, "sticky_firecracker/tag", DynamicTagCraftingRecipe.Mode.STICKY, YearEchoItemTags.STICKY_TARGETS,
				Ingredient.of(YearEchoItemTags.STICKY_TARGETS), Ingredient.of(Tags.Items.SLIME_BALLS));
		addDynamicRecipe(craftingRecipes, "waxing/tag", DynamicTagCraftingRecipe.Mode.WAX, YearEchoItemTags.WAXABLE_ITEMS,
				Ingredient.of(YearEchoItemTags.WAXABLE_ITEMS), Ingredient.of(Items.HONEYCOMB));
		addDynamicRecipe(craftingRecipes, "unwaxing/tag", DynamicTagCraftingRecipe.Mode.UNWAX, YearEchoItemTags.UNWAXABLE_ITEMS,
				Ingredient.of(YearEchoItemTags.UNWAXABLE_ITEMS), Ingredient.of(ItemTags.AXES));
		registration.addRecipes(RecipeTypes.CRAFTING, craftingRecipes);

		List<ItemStack> worldItems = taggedItems(YearEchoItemTags.PYROTECHNICS)
				.map(ItemStack::new).filter(FirecrackerWaterproof::canCoat).toList();
		if (!worldItems.isEmpty()) {
			List<ItemStack> waxedWorldItems = worldItems.stream().map(FirecrackerWaterproof::applyCoating).toList();
			registration.addRecipes(WorldWaxingCategory.RECIPE_TYPE, List.of(
					new WorldWaxingRecipe(worldItems, Ingredient.of(Items.HONEYCOMB), waxedWorldItems,
							WorldWaxingCategory.WAX_HINT_KEY),
					new WorldWaxingRecipe(waxedWorldItems, Ingredient.of(ItemTags.AXES), worldItems,
							WorldWaxingCategory.UNWAX_HINT_KEY)));
		}
	}

	@Override
	public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
		registration.getCraftingCategory().addExtension(DynamicTagCraftingRecipe.class,
				new ICraftingCategoryExtension<>() {
					@Override
					public void setRecipe(
							@NotNull RecipeHolder<DynamicTagCraftingRecipe> holder,
							@NotNull IRecipeLayoutBuilder builder,
							@NotNull ICraftingGridHelper grid,
							@NotNull IFocusGroup focuses) {
						DynamicTagCraftingRecipe recipe = holder.value();
						List<ItemStack> targets = taggedItems(recipe.targetTag()).map(ItemStack::new)
								.map(stack -> displayTarget(recipe.mode(), stack))
								.filter(stack -> recipe.mode() != DynamicTagCraftingRecipe.Mode.WAX
										|| !FirecrackerWaterproof.hasCoating(stack)).toList();
						List<List<ItemStack>> materials = recipe.getIngredients().stream().skip(1)
								.map(YearEchoJeiPlugin::stacks).toList();
						List<ItemStack> results = targets.stream()
								.map(target -> dynamicResult(recipe.mode(), target)).toList();
						var targetSlot = builder.addInputSlot(1, 19).addItemStacks(targets);
						for (int index = 0; index < materials.size(); index++) {
							builder.addInputSlot(19 + 18 * index, 19).addItemStacks(materials.get(index));
						}
						var output = grid.createAndSetOutputs(builder, results);
						builder.createFocusLink(targetSlot, output);
						builder.setShapeless();

					}
				});
	}

	@Override
	public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
		registration.addRecipeCatalysts(WorldWaxingCategory.RECIPE_TYPE, Items.HONEYCOMB);
	}
}
