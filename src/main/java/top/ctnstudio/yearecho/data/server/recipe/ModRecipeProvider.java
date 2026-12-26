package top.ctnstudio.yearecho.data.server.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SpecialRecipeBuilder;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.recipe.StickyFirecrackerRecipe;
import top.ctnstudio.yearecho.common.recipe.UnwaxingRecipe;
import top.ctnstudio.yearecho.common.recipe.WaxingRecipe;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.concurrent.CompletableFuture;

public class ModRecipeProvider extends RecipeProvider {
	public ModRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void buildRecipes(@NotNull RecipeOutput recipeOutput) {
		buildFestivalPrepRecipes(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIREWORK_RACK.get())
				.requires(Items.STICK)
				.requires(Items.STICK)
				.requires(Items.IRON_INGOT)
				.unlockedBy("has_material", has(Items.IRON_INGOT))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIREWORK_WORKBENCH.get())
				.requires(Items.CRAFTING_TABLE)
				.requires(Items.PAPER)
				.requires(Items.FIREWORK_ROCKET)
				.unlockedBy("has_material", has(Items.FIREWORK_ROCKET))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIREWORK_TUBE_LONG.get())
				.requires(Items.BAMBOO)
				.requires(Items.PAPER)
				.requires(YearEchoItems.FIREWORK_TUBE_NORMAL.get())
				.unlockedBy("has_material", has(YearEchoItems.FIREWORK_TUBE_NORMAL.get()))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIRECRACKER_NORMAL.get())
				.requires(Items.PAPER)
				.requires(Tags.Items.DYES_RED)
				.requires(Items.BAMBOO)
				.requires(Tags.Items.GUNPOWDERS)
				.unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIRECRACKER_MATCH.get(), 2)
				.requires(Items.PAPER)
				.requires(Tags.Items.DYES_RED)
				.requires(Tags.Items.RODS_WOODEN)
				.requires(Tags.Items.GUNPOWDERS)
				.unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIRECRACKER_TWO_STAGE.get())
				.requires(Items.PAPER)
				.requires(Tags.Items.DYES_RED)
				.requires(Items.BAMBOO)
				.requires(Tags.Items.GUNPOWDERS)
				.requires(Tags.Items.GUNPOWDERS)
				.unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIRECRACKER_SNAP.get(), 4)
				.requires(Items.PAPER)
				.requires(Tags.Items.SANDS_COLORLESS)
				.requires(Tags.Items.GUNPOWDERS)
				.unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
				.save(recipeOutput);

		ShapedRecipeBuilder.shaped(RecipeCategory.MISC, YearEchoItems.FIREWORK_SPARKLER.get(), 2)
				.pattern(" G ")
				.pattern(" N ")
				.pattern(" S ")
				.define('G', Tags.Items.GUNPOWDERS)
				.define('N', Tags.Items.NUGGETS_GOLD)
				.define('S', Tags.Items.RODS_WOODEN)
				.unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
				.save(recipeOutput);

		ShapedRecipeBuilder.shaped(RecipeCategory.MISC, YearEchoItems.FIREWORK_TUBE_NORMAL.get())
				.pattern("PRP")
				.pattern("PGP")
				.pattern("BGB")
				.define('P', Items.PAPER)
				.define('R', Tags.Items.DYES_RED)
				.define('G', Tags.Items.GUNPOWDERS)
				.define('B', Items.BAMBOO)
				.unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
				.save(recipeOutput);

		ShapedRecipeBuilder.shaped(RecipeCategory.MISC, YearEchoItems.FIREWORK_TUBE_LARGE.get())
				.pattern("GRG")
				.pattern("PFP")
				.pattern("BGB")
				.define('G', Tags.Items.GUNPOWDERS)
				.define('R', Tags.Items.DYES_RED)
				.define('P', Items.PAPER)
				.define('F', YearEchoItems.FIREWORK_TUBE_NORMAL.get())
				.define('B', Items.BAMBOO)
				.unlockedBy("has_festival_firework", has(YearEchoItems.FIREWORK_TUBE_NORMAL.get()))
				.save(recipeOutput);

		buildBasinAndDecorationRecipes(recipeOutput);
	}

	private void buildBasinAndDecorationRecipes(RecipeOutput recipeOutput) {
		ShapedRecipeBuilder.shaped(RecipeCategory.MISC, YearEchoItems.IRON_BASIN.get())
				.pattern("P P")
				.pattern("PPP")
				.define('P', Items.HEAVY_WEIGHTED_PRESSURE_PLATE)
				.unlockedBy("has_heavy_weighted_pressure_plate", has(Items.HEAVY_WEIGHTED_PRESSURE_PLATE))
				.save(recipeOutput);

		ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, YearEchoItems.GRAIN_SHOVEL.get())
				.pattern("III").pattern(" I ").pattern(" S ").define('I', Items.IRON_INGOT).define('S', Items.STICK)
				.unlockedBy("has_iron", has(Items.IRON_INGOT)).save(recipeOutput);
		ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, YearEchoItems.DUSTPAN.get())
				.pattern(" S ").pattern("I I").pattern("WWW").define('I', Items.IRON_NUGGET)
				.define('S', Items.STICK).define('W', Items.OAK_SLAB)
				.unlockedBy("has_slab", has(Items.OAK_SLAB)).save(recipeOutput);
		ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, YearEchoItems.TRASH_BIN.get())
				.pattern("I I").pattern("I I").pattern("WWW").define('I', Items.IRON_INGOT).define('W', Items.OAK_SLAB)
				.unlockedBy("has_iron", has(Items.IRON_INGOT)).save(recipeOutput);

		ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, YearEchoItems.BROOM.get())
				.pattern(" S ")
				.pattern(" S ")
				.pattern("WWW")
				.define('S', Items.STICK)
				.define('W', Items.WHEAT)
				.unlockedBy("has_wheat", has(Items.WHEAT))
				.save(recipeOutput);

		ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, YearEchoItems.LIGHTER.get())
				.pattern("IF")
				.pattern("IR")
				.define('I', Tags.Items.INGOTS_IRON)
				.define('F', Items.FLINT)
				.define('R', Tags.Items.DYES_RED)
				.unlockedBy("has_iron_ingot", has(Tags.Items.INGOTS_IRON))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FIRECRACKER_CHAIN.get())
				.requires(YearEchoItems.FIRECRACKER_NORMAL.get(), 3)
				.requires(Tags.Items.STRINGS)
				.unlockedBy("has_firecracker", has(YearEchoItems.FIRECRACKER_NORMAL.get()))
				.save(recipeOutput);
		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.GREEN_FUSE.get(), 8)
				.requires(Tags.Items.STRINGS)
				.requires(Tags.Items.GUNPOWDERS)
				.requires(Items.PAPER)
				.unlockedBy("has_gunpowder", has(Tags.Items.GUNPOWDERS))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.YELLOW_FUSE.get(), 4)
				.requires(YearEchoItems.GREEN_FUSE.get(), 4)
				.requires(Tags.Items.DUSTS_REDSTONE)
				.requires(Tags.Items.GUNPOWDERS)
				.unlockedBy("has_green_fuse", has(YearEchoItems.GREEN_FUSE.get()))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.RED_FUSE.get(), 4)
				.requires(YearEchoItems.YELLOW_FUSE.get(), 4)
				.requires(Items.BLAZE_POWDER)
				.requires(Tags.Items.GUNPOWDERS)
				.unlockedBy("has_yellow_fuse", has(YearEchoItems.YELLOW_FUSE.get()))
				.save(recipeOutput);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.WHITE_FUSE.get(), 4)
				.requires(YearEchoItems.RED_FUSE.get(), 4)
				.requires(Items.SUGAR)
				.requires(Tags.Items.GUNPOWDERS)
				.unlockedBy("has_red_fuse", has(YearEchoItems.RED_FUSE.get()))
				.save(recipeOutput);

		SpecialRecipeBuilder.special(StickyFirecrackerRecipe::new)
				.save(recipeOutput, YearEcho.id("sticky_firecracker").toString());
		SpecialRecipeBuilder.special(WaxingRecipe::new)
				.save(recipeOutput, YearEcho.id("waxing").toString());
		SpecialRecipeBuilder.special(UnwaxingRecipe::new)
				.save(recipeOutput, YearEcho.id("unwaxing").toString());
	}

	private void festivalRecipe(RecipeOutput output, ItemLike result, int count, ItemLike... ingredients) {
		ShapelessRecipeBuilder recipe = ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, result, count);
		for (ItemLike ingredient : ingredients) {
			recipe.requires(ingredient);
		}
		recipe.unlockedBy("has_material", has(ingredients[0])).save(output);
	}

	private void buildFestivalPrepRecipes(RecipeOutput output) {
		ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, YearEchoItems.LABA_PORRIDGE.get())
				.requires(Tags.Items.CROPS_WHEAT)
				.requires(Tags.Items.CROPS_BEETROOT)
				.requires(Items.BOWL)
				.unlockedBy("has_bowl", has(Items.BOWL))
				.save(output);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.FOOD, YearEchoItems.LABA_GARLIC.get())
				.requires(Items.ALLIUM)
				.requires(Items.SUGAR)
				.requires(Items.GLASS_BOTTLE)
				.unlockedBy("has_allium", has(Items.ALLIUM))
				.save(output);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.KITCHEN_GOD_CANDY.get())
				.requires(Tags.Items.CROPS_WHEAT)
				.requires(Items.SUGAR)
				.unlockedBy("has_sugar", has(Items.SUGAR))
				.save(output);

		ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, YearEchoItems.FESTIVAL_GUIDE.get())
				.requires(Items.BOOK)
				.requires(Tags.Items.DYES_RED)
				.unlockedBy("has_book", has(Items.BOOK))
				.save(output);

		festivalRecipe(output, YearEchoItems.FIRECRACKER_LARGE.get(), 1, YearEchoItems.FIRECRACKER_NORMAL.get(), YearEchoItems.FIRECRACKER_NORMAL.get(), Items.PAPER);
		festivalRecipe(output, YearEchoItems.BIG_RED_FIRECRACKER.get(), 1, YearEchoItems.FIRECRACKER_CHAIN.get(), YearEchoItems.FIRECRACKER_CHAIN.get(), YearEchoItems.RED_PAPER.get());
		festivalRecipe(output, YearEchoItems.SKY_MONKEY.get(), 1, YearEchoItems.FIRECRACKER_NORMAL.get(), Items.STICK, Items.FEATHER);
		festivalRecipe(output, YearEchoItems.RED_PAPER.get(), 1, Items.PAPER, Items.RED_DYE);
		festivalRecipe(output, YearEchoItems.WRITING_BRUSH.get(), 1, Items.BAMBOO, Items.FEATHER, Items.INK_SAC);
		festivalRecipe(output, YearEchoItems.VERTICAL_COUPLET.get(), 2, YearEchoItems.RED_PAPER.get(), YearEchoItems.RED_PAPER.get(), Items.INK_SAC);
		festivalRecipe(output, YearEchoItems.COUPLET_BANNER.get(), 1, YearEchoItems.RED_PAPER.get(), YearEchoItems.RED_PAPER.get(), Items.GOLD_NUGGET);
		festivalRecipe(output, YearEchoItems.FU.get(), 1, YearEchoItems.RED_PAPER.get(), Items.INK_SAC);
		festivalRecipe(output, YearEchoItems.DIAMOND_PAINTING.get(), 1, YearEchoItems.RED_PAPER.get(), Items.PAPER);
		festivalRecipe(output, YearEchoItems.PAPER_CUT.get(), 1, YearEchoItems.RED_PAPER.get(), Items.RED_DYE);
		festivalRecipe(output, YearEchoItems.QIN_QIONG_PRINT.get(), 1, YearEchoItems.RED_PAPER.get(), Items.PAPER, Items.IRON_NUGGET);
		festivalRecipe(output, YearEchoItems.YUCHI_GONG_PRINT.get(), 1, YearEchoItems.RED_PAPER.get(), Items.PAPER, Items.CHARCOAL);
		festivalRecipe(output, YearEchoItems.ZHONG_KUI_PRINT.get(), 1, YearEchoItems.RED_PAPER.get(), Items.PAPER, Items.ROTTEN_FLESH);
		festivalRecipe(output, YearEchoItems.CAISHEN_PRINT.get(), 1, YearEchoItems.RED_PAPER.get(), Items.PAPER, Items.GOLD_NUGGET);
		festivalRecipe(output, YearEchoItems.RED_LANTERN.get(), 1, YearEchoItems.RED_PAPER.get(), Items.TORCH, Items.STRING);
		festivalRecipe(output, YearEchoItems.FESTIVAL_LANTERN.get(), 1, YearEchoItems.RED_PAPER.get(), Items.GLOWSTONE_DUST, Items.STRING);
		festivalRecipe(output, YearEchoItems.MEDIUM_RED_LANTERN.get(), 1, YearEchoItems.RED_LANTERN.get(), YearEchoItems.RED_LANTERN.get(), Items.BAMBOO);
		festivalRecipe(output, YearEchoItems.LARGE_RED_LANTERN.get(), 1, YearEchoItems.MEDIUM_RED_LANTERN.get(), YearEchoItems.RED_LANTERN.get(), Items.BAMBOO);
		festivalRecipe(output, YearEchoItems.MEDIUM_FESTIVAL_LANTERN.get(), 1, YearEchoItems.FESTIVAL_LANTERN.get(), YearEchoItems.FESTIVAL_LANTERN.get(), Items.BAMBOO);
		festivalRecipe(output, YearEchoItems.LARGE_FESTIVAL_LANTERN.get(), 1, YearEchoItems.MEDIUM_FESTIVAL_LANTERN.get(), YearEchoItems.FESTIVAL_LANTERN.get(), Items.BAMBOO);
		festivalRecipe(output, YearEchoItems.INCENSE.get(), 3, Items.STICK, Items.CHARCOAL, Items.WHEAT);
		festivalRecipe(output, YearEchoItems.INCENSE_BURNER.get(), 1, Items.BRICK, Items.BRICK, Items.BOWL);
		festivalRecipe(output, YearEchoItems.KITCHEN_GOD_ALTAR.get(), 1, Items.SMOKER, YearEchoItems.RED_PAPER.get(), Items.BRICK);
		festivalRecipe(output, YearEchoItems.CAISHEN_STATUE.get(), 1, YearEchoItems.CAISHEN_PRINT.get(), Items.GOLD_INGOT, Items.STONE);
		festivalRecipe(output, YearEchoItems.GUZHENG.get(), 1, Items.STRING, Items.STRING, Items.STRING, Items.OAK_SLAB, Items.BAMBOO);
		festivalRecipe(output, YearEchoItems.GUZHENG_STAND.get(), 1, Items.OAK_SLAB, Items.STICK, Items.STICK);
		festivalRecipe(output, YearEchoItems.RED_ENVELOPE.get(), 1, YearEchoItems.RED_PAPER.get(), Items.GOLD_NUGGET);
		festivalRecipe(output, YearEchoItems.COPPER_COIN.get(), 4, Items.COPPER_INGOT, Items.IRON_NUGGET);
		festivalRecipe(output, YearEchoItems.GOLD_INGOT_SYCEE.get(), 1, Items.GOLD_INGOT, Items.GOLD_INGOT, Items.GOLD_NUGGET);
		festivalRecipe(output, YearEchoItems.LANTERN_RIDDLE.get(), 1, Items.PAPER, Items.INK_SAC, Items.STRING);
		festivalRecipe(output, YearEchoItems.IRON_FLOWER.get(), 1, Items.IRON_NUGGET, Items.BLAZE_POWDER, Items.STICK);
		festivalRecipe(output, YearEchoItems.DRAGON_DANCE.get(), 1, YearEchoItems.RED_PAPER.get(), Items.BAMBOO, Items.STRING, Items.GOLD_NUGGET);
		festivalRecipe(output, YearEchoItems.LION_DANCE.get(), 1, YearEchoItems.RED_PAPER.get(), Items.BAMBOO, Items.STRING, Items.RED_DYE);
		festivalRecipe(output, YearEchoItems.WHOLE_FISH.get(), 1, Items.COOKED_COD, Items.CARROT, Items.BOWL);
		festivalRecipe(output, YearEchoItems.POON_CHOI.get(), 1, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN, Items.CARROT, Items.BOWL);
		festivalRecipe(output, YearEchoItems.RICE_CAKE.get(), 1, Items.WHEAT, Items.WHEAT, Items.SUGAR, Items.BOWL);
		festivalRecipe(output, YearEchoItems.DUMPLING.get(), 3, Items.WHEAT, Items.PORKCHOP, Items.CARROT);
		festivalRecipe(output, YearEchoItems.CANDY.get(), 2, Items.SUGAR, Items.HONEY_BOTTLE);
		festivalRecipe(output, YearEchoItems.RED_DATE.get(), 2, Items.SWEET_BERRIES, Items.SUGAR);
		festivalRecipe(output, YearEchoItems.TANGYUAN.get(), 1, Items.WHEAT, Items.SUGAR, Items.BOWL);
		festivalRecipe(output, YearEchoItems.YUANXIAO.get(), 1, Items.WHEAT, Items.SUGAR, Items.COCOA_BEANS);
		festivalRecipe(output, YearEchoItems.BEIJING_SAUCE_PORK.get(), 1, Items.COOKED_PORKCHOP, Items.COCOA_BEANS, Items.ALLIUM);
		festivalRecipe(output, YearEchoItems.PINE_NUT_CORN.get(), 1, Items.WHEAT, Items.PUMPKIN_SEEDS, Items.CARROT);
		festivalRecipe(output, YearEchoItems.GINGER_COLA.get(), 1, Items.GLASS_BOTTLE, Items.SUGAR, Items.COCOA_BEANS, Items.CARROT);
		festivalRecipe(output, YearEchoItems.BRAISED_LIONS_HEAD.get(), 1, Items.COOKED_PORKCHOP, Items.WHEAT, Items.BEETROOT);
		festivalRecipe(output, YearEchoItems.CANDIED_SWEET_POTATO.get(), 1, Items.BAKED_POTATO, Items.SUGAR, Items.HONEY_BOTTLE);
		festivalRecipe(output, YearEchoItems.GRANDMAS_PICKLED_GREENS.get(), 1, Items.DRIED_KELP, Items.BEETROOT, Items.BOWL);
		festivalRecipe(output, YearEchoItems.LANGFANG_PORK_GARLIC_SCAPES.get(), 1, Items.COOKED_PORKCHOP, Items.ALLIUM, Items.CARROT);
		festivalRecipe(output, YearEchoItems.BAODING_BRAISED_CHICKEN.get(), 1, Items.COOKED_CHICKEN, Items.COCOA_BEANS, Items.ALLIUM);
		festivalRecipe(output, YearEchoItems.CRISPY_PORK.get(), 1, Items.COOKED_PORKCHOP, Items.WHEAT, Items.EGG);
		festivalRecipe(output, YearEchoItems.JIANFU_PORK.get(), 1, Items.COOKED_PORKCHOP, Items.BROWN_MUSHROOM, Items.SUGAR);
		festivalRecipe(output, YearEchoItems.ROAST_CHICKEN.get(), 1, Items.COOKED_CHICKEN, Items.HONEY_BOTTLE);
	}
}
