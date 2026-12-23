package top.ctnstudio.yearecho.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import top.ctnstudio.yearecho.YearEcho;

public class YearEchoEntityTypeTags {
	public static final TagKey<EntityType<?>> FIRECRACKERS = common("firecrackers");
	public static final TagKey<EntityType<?>> FIREWORKS = common("fireworks");
	public static final TagKey<EntityType<?>> PYROTECHNICS = common("pyrotechnics");
	public static final TagKey<EntityType<?>> PHYSICS_BODIES = create("physics_bodies");
	public static final TagKey<EntityType<?>> FRIGHTENED_BY_FIRECRACKERS = create("frightened_by_firecrackers");
	public static final TagKey<EntityType<?>> PHYSICAL_FIRECRACKERS = create("physical_firecrackers");
	public static final TagKey<EntityType<?>> PHYSICAL_FIREWORKS = create("physical_fireworks");

	private static TagKey<EntityType<?>> common(String name) {
		return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("c", name));
	}

	private static TagKey<EntityType<?>> create(String name) {
		return TagKey.create(Registries.ENTITY_TYPE, YearEcho.id(name));
	}
}
