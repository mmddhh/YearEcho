package top.ctnstudio.yearecho.data.server.tag;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.EntityTypeTagsProvider;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypeTags;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

import java.util.concurrent.CompletableFuture;

public final class ModEntityTypeTagsProvider extends EntityTypeTagsProvider {
	public ModEntityTypeTagsProvider(
			PackOutput output,
			CompletableFuture<HolderLookup.Provider> registries,
			ExistingFileHelper existingFiles) {
		super(output, registries, YearEcho.MOD_ID, existingFiles);
	}

	@Override
	protected void addTags(HolderLookup.@NotNull Provider lookup) {
		tag(YearEchoEntityTypeTags.PHYSICAL_FIRECRACKERS).add(
				YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), YearEchoEntityTypes.FIRECRACKER_LARGE.get(),
				YearEchoEntityTypes.FIRECRACKER_TWO_STAGE.get(), YearEchoEntityTypes.FIRECRACKER_CHAIN.get(),
				YearEchoEntityTypes.BIG_RED_FIRECRACKER.get());
		tag(YearEchoEntityTypeTags.FIRECRACKERS).addTag(YearEchoEntityTypeTags.PHYSICAL_FIRECRACKERS)
				.add(YearEchoEntityTypes.FIRECRACKER_SNAP.get());
		tag(YearEchoEntityTypeTags.PHYSICAL_FIREWORKS).add(YearEchoEntityTypes.FIREWORK_TUBE_LONG.get(), YearEchoEntityTypes.FIREWORK_TUBE_NORMAL.get(),
				YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(), YearEchoEntityTypes.FIREWORK_ROCKET.get());
		tag(YearEchoEntityTypeTags.FIREWORKS).addTag(YearEchoEntityTypeTags.FIRECRACKERS).addTag(YearEchoEntityTypeTags.PHYSICAL_FIREWORKS);
		tag(YearEchoEntityTypeTags.PYROTECHNICS).addTag(YearEchoEntityTypeTags.FIREWORKS);
		tag(YearEchoEntityTypeTags.PHYSICS_BODIES)
				.addTag(YearEchoEntityTypeTags.PHYSICAL_FIRECRACKERS)
				.addTag(YearEchoEntityTypeTags.PHYSICAL_FIREWORKS)
				.add(YearEchoEntityTypes.FLYING_BASIN.get(), YearEchoEntityTypes.PHYSICS_ITEM.get());

		tag(YearEchoEntityTypeTags.FRIGHTENED_BY_FIRECRACKERS)
				.addTag(EntityTypeTags.SKELETONS)
				.addTag(EntityTypeTags.ZOMBIES)
				.add(EntityType.CREEPER);
	}
}
