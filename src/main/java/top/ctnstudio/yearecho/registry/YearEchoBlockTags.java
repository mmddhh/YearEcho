package top.ctnstudio.yearecho.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import top.ctnstudio.yearecho.YearEcho;

public final class YearEchoBlockTags {

	public static final TagKey<Block> FUSES = create("fuses");
	public static final TagKey<Block> LANTERNS = common("lanterns");
	public static final TagKey<Block> WRITABLE_PAPERS = create("writable_papers");
	public static final TagKey<Block> PAPER_DECORATIONS = create("paper_decorations");
	public static final TagKey<Block> MULTIBLOCK_LANTERNS = create("multiblock_lanterns");

	private static TagKey<Block> common(String name) {
		return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", name));
	}

	private static TagKey<Block> create(String name) {
		return TagKey.create(Registries.BLOCK, YearEcho.id(name));
	}
}
