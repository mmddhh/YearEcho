package top.ctnstudio.yearecho.common.decoration;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

public final class WindowCutout extends Block {
	private static final MapCodec<WindowCutout> CODEC = simpleCodec(WindowCutout::new);
	private static final BooleanProperty PANE = BooleanProperty.create("pane");

	public WindowCutout(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(PANE, false));
	}

	@Override
	protected MapCodec<WindowCutout> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(HORIZONTAL_FACING, PANE);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (!face.getAxis().isHorizontal()) {
			return null;
		}
		BlockState support = context.getLevel().getBlockState(context.getClickedPos().relative(face.getOpposite()));
		boolean pane = support.is(Tags.Blocks.GLASS_PANES);
		if (!pane && !support.is(Tags.Blocks.GLASS_BLOCKS)) {
			return null;
		}
		return defaultBlockState().setValue(HORIZONTAL_FACING, face).setValue(PANE, pane);
	}

	@Override
	public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockState support = level.getBlockState(pos.relative(state.getValue(HORIZONTAL_FACING).getOpposite()));
		return support.is(Tags.Blocks.GLASS_BLOCKS) || support.is(Tags.Blocks.GLASS_PANES);
	}

	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
	                              BlockPos pos, BlockPos neighborPos) {
		if (direction != state.getValue(HORIZONTAL_FACING).getOpposite()) {
			return state;
		}
		if (!canSurvive(state, level, pos)) {
			return Blocks.AIR.defaultBlockState();
		}
		return state.setValue(PANE, neighbor.is(Tags.Blocks.GLASS_PANES));
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(HORIZONTAL_FACING)) {
			case NORTH -> box(0, 0, 14, 16, 16, 16);
			case SOUTH -> box(0, 0, 0, 16, 16, 2);
			case WEST -> box(14, 0, 0, 16, 16, 16);
			case EAST -> box(0, 0, 0, 2, 16, 16);
			default -> throw new IllegalStateException("Vertical window face");
		};
	}
}
