package top.ctnstudio.yearecho.common.gameplay.granular;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class TrashBinBlock extends Block {
	private static final MapCodec<TrashBinBlock> CODEC = simpleCodec(TrashBinBlock::new);
	private static final VoxelShape BIN = Shapes.or(box(1, 0, 1, 15, 2, 15), box(1, 2, 1, 2, 15, 15),
			box(14, 2, 1, 15, 15, 15), box(2, 2, 1, 14, 15, 2), box(2, 2, 14, 14, 15, 15));

	public TrashBinBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<TrashBinBlock> codec() {
		return CODEC;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		return BIN;
	}
}
