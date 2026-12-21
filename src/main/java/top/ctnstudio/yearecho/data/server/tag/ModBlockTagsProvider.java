package top.ctnstudio.yearecho.data.server.tag;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.registry.YearEchoBlockTags;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

import java.util.concurrent.CompletableFuture;

public final class ModBlockTagsProvider extends BlockTagsProvider {
	public ModBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries, ExistingFileHelper files) {
		super(output, registries, YearEcho.MOD_ID, files);
	}

	static Block[] fuses() {
		return new Block[]{YearEchoBlocks.GREEN_FUSE.get(), YearEchoBlocks.YELLOW_FUSE.get(), YearEchoBlocks.RED_FUSE.get(), YearEchoBlocks.WHITE_FUSE.get()};
	}

	static Block[] multiblockLanterns() {
		return new Block[]{YearEchoBlocks.MEDIUM_RED_LANTERN.get(), YearEchoBlocks.MEDIUM_FESTIVAL_LANTERN.get(),
				YearEchoBlocks.LARGE_RED_LANTERN.get(), YearEchoBlocks.LARGE_FESTIVAL_LANTERN.get()};
	}

	static Block[] writablePapers() {
		return new Block[]{YearEchoBlocks.VERTICAL_COUPLET.get(), YearEchoBlocks.COUPLET_BANNER.get(), YearEchoBlocks.DIAMOND_PAINTING.get()};
	}

	@Override
	protected void addTags(HolderLookup.@NotNull Provider lookup) {
		tag(YearEchoBlockTags.FUSES).add(fuses());
		tag(YearEchoBlockTags.MULTIBLOCK_LANTERNS).add(multiblockLanterns());
		tag(YearEchoBlockTags.LANTERNS).addTag(YearEchoBlockTags.MULTIBLOCK_LANTERNS)
				.add(YearEchoBlocks.RED_LANTERN.get(), YearEchoBlocks.FESTIVAL_LANTERN.get());
		tag(YearEchoBlockTags.WRITABLE_PAPERS).add(writablePapers());
		tag(YearEchoBlockTags.PAPER_DECORATIONS).addTag(YearEchoBlockTags.WRITABLE_PAPERS)
				.add(YearEchoBlocks.FU.get(), YearEchoBlocks.PAPER_CUT.get());
	}
}
