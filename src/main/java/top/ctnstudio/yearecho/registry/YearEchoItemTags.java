package top.ctnstudio.yearecho.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import top.ctnstudio.yearecho.YearEcho;

public class YearEchoItemTags {
	public static final TagKey<Item> FIRECRACKERS = common("firecrackers");
	public static final TagKey<Item> FIREWORKS = common("fireworks");
	public static final TagKey<Item> PYROTECHNICS = common("pyrotechnics");
	public static final TagKey<Item> FUSES = create("fuses");
	public static final TagKey<Item> LANTERNS = common("lanterns");
	public static final TagKey<Item> WRITABLE_PAPERS = create("writable_papers");
	public static final TagKey<Item> PAPER_DECORATIONS = create("paper_decorations");
	public static final TagKey<Item> THROWABLE_FIRECRACKERS = create("throwable_firecrackers");
	public static final TagKey<Item> IGNITERS = create("igniters");
	public static final TagKey<Item> STICKY_TARGETS = create("sticky_targets");
	public static final TagKey<Item> WAXABLE_ITEMS = create("waxable_items");
	public static final TagKey<Item> UNWAXABLE_ITEMS = create("unwaxable_items");
	public static final TagKey<Item> CHARGEABLE_FIRECRACKERS = create("chargeable_firecrackers");
	public static final TagKey<Item> PLACEABLE_FIRECRACKERS = create("placeable_firecrackers");
	public static final TagKey<Item> FIREWORK_TUBES = create("firework_tubes");
	public static final TagKey<Item> MULTIBLOCK_LANTERNS = create("multiblock_lanterns");

	private static TagKey<Item> common(String name) {
		return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", name));
	}

	private static TagKey<Item> create(String name) {
		return TagKey.create(Registries.ITEM, YearEcho.id(name));
	}
}
