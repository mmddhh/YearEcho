package top.ctnstudio.yearecho.common.gameplay.granular;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public final class GrainBlock extends BaseEntityBlock {
	public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static final MapCodec<GrainBlock> CODEC = simpleCodec(GrainBlock::new);
	private static final VoxelShape PAN = box(1, 0, 1, 15, 3, 15);

	public GrainBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<GrainBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new GrainCell(pos, state);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
		return PAN;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.getMainHandItem().isEmpty() || !player.mayBuild()
				|| !level.mayInteract(player, pos) || !(level.getBlockEntity(pos) instanceof GrainCell cell)) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel server) {
			ItemStack stack = new ItemStack(YearEchoItems.DUSTPAN.get());
			GrainTool.identify(stack, cell.key());
			cell.cargo().write(stack);
			if (!cell.takePan(server)) {
				return InteractionResult.FAIL;
			}
			player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		}
		return InteractionResult.sidedSuccess(level.isClientSide());
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
		if (!state.is(next.getBlock()) && level instanceof ServerLevel
				&& level.getBlockEntity(pos) instanceof GrainCell cell && !cell.taken()) {
			ItemStack stack = new ItemStack(YearEchoItems.DUSTPAN.get());
			GrainTool.identify(stack, cell.key());
			cell.cargo().write(stack);
			popResource(level, pos, stack);
		}
		super.onRemove(state, level, pos, next, moving);
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos neighbor, boolean moving) {
		if (level instanceof ServerLevel) {
			level.scheduleTick(pos, this, 2);
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!Block.canSupportCenter(level, pos.below(), Direction.UP)) {
			level.removeBlock(pos, false);
		}
	}
}
