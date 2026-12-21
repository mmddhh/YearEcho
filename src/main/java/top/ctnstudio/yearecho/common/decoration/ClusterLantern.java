package top.ctnstudio.yearecho.common.decoration;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;

public abstract class ClusterLantern extends FestivalFixture {
	private static final IntegerProperty MEDIUM_PART = IntegerProperty.create("part", 0, 7);
	private static final IntegerProperty LARGE_PART = IntegerProperty.create("part", 0, 26);
	public final int size;
	private final BlockPos[] offsets;

	private ClusterLantern(Properties properties, int size) {
		super(properties);
		this.size = size;
		offsets = new BlockPos[size * size * size];
		int pivot = (size - 1) / 2;
		for (int index = 0; index < offsets.length; index++) {
			int column = (index + pivot) % size - pivot;
			int row = (index / size + pivot) % size - pivot;
			offsets[index] = new BlockPos(column, -(index / (size * size)), row);
		}
		registerDefaultState(defaultBlockState().setValue(part(), 0).setValue(POWERED, false));
	}

	private IntegerProperty part() {
		return this instanceof Medium ? MEDIUM_PART : LARGE_PART;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BlockStateProperties.HORIZONTAL_FACING, LIT, POWERED, part());
	}

	public BlockPos anchor(BlockPos pos, BlockState state) {
		return pos.subtract(offsets[state.getValue(part())]);
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return state.getValue(part()) == 0 ? new Display(pos, state) : null;
	}

	@Override
	public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return Block.canSupportCenter(level, anchor(pos, state).above(), Direction.DOWN);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		if (context.getClickedFace() != Direction.DOWN || !context.canPlace()) {
			return null;
		}
		var level = context.getLevel();
		var origin = context.getClickedPos();
		var player = context.getPlayer();
		if (!canSurvive(defaultBlockState(), level, origin)) {
			return null;
		}
		for (BlockPos offset : offsets) {
			var pos = origin.offset(offset);
			if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
					|| !level.getBlockState(pos).canBeReplaced(context) || level.getBlockEntity(pos) != null
					|| player != null && (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.DOWN, context.getItemInHand()))) {
				return null;
			}
		}
		boolean powered = powered(level, origin);
		return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite())
				.setValue(POWERED, powered).setValue(LIT, powered);
	}

	private boolean powered(Level level, BlockPos origin) {
		for (BlockPos offset : offsets) {
			if (level.hasNeighborSignal(origin.offset(offset))) {
				return true;
			}
		}
		return false;
	}

	public void toggle(Level level, BlockPos pos, BlockState state) {
		sync(level, anchor(pos, state), state.getValue(POWERED), !state.getValue(LIT));
	}

	private void sync(Level level, BlockPos origin, boolean powered, boolean lit) {
		for (int index = 0; index < offsets.length; index++) {
			BlockPos pos = origin.offset(offsets[index]);
			var state = level.getBlockState(pos);
			if (state.is(this) && state.getValue(part()) == index) {
				level.setBlock(pos, state.setValue(POWERED, powered).setValue(LIT, lit), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
			}
		}
	}

	@Override
	public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos changed, boolean moved) {
		if (level.isClientSide() || neighbor == this) {
			return;
		}
		var origin = anchor(pos, state);
		boolean powered = powered(level, origin);
		if (powered != state.getValue(POWERED)) {
			sync(level, origin, powered, powered);
		}
	}

	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
	                              BlockPos pos, BlockPos neighborPos) {
		return direction == Direction.UP && state.getValue(part()) == 0 && !canSurvive(state, level, pos)
				? Blocks.AIR.defaultBlockState() : state;
	}

	@Override
	public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
		super.onRemove(state, level, pos, next, moved);
		if (!level.isClientSide() && !next.is(this)) {
			removeParts(level, pos, state);
		}
	}

	private void removeParts(Level level, BlockPos pos, BlockState state) {
		BlockPos origin = anchor(pos, state);
		if (!origin.equals(pos)) {
			var root = level.getBlockState(origin);
			if (root.is(this) && root.getValue(part()) == 0) {
				level.removeBlock(origin, false);
			}
			return;
		}
		for (int index = 1; index < offsets.length; index++) {
			var target = origin.offset(offsets[index]);
			var cell = level.getBlockState(target);
			if (cell.is(this) && cell.getValue(part()) == index) {
				level.removeBlock(target, false);
			}
		}
	}

	public static final class Medium extends ClusterLantern {
		private static final MapCodec<Medium> CODEC = simpleCodec(Medium::new);

		public Medium(Properties properties) {
			super(properties, 2);
		}

		@Override
		protected MapCodec<Medium> codec() {
			return CODEC;
		}
	}

	public static final class Large extends ClusterLantern {
		private static final MapCodec<Large> CODEC = simpleCodec(Large::new);

		public Large(Properties properties) {
			super(properties, 3);
		}

		@Override
		protected MapCodec<Large> codec() {
			return CODEC;
		}
	}

	public static final class Placement extends BlockItem {
		public Placement(Block block, Properties properties) {
			super(block, properties);
		}

		@Override
		protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
			var lantern = (ClusterLantern) getBlock();
			var level = context.getLevel();
			var origin = context.getClickedPos();
			BlockState[] previous = new BlockState[lantern.offsets.length];
			for (int index = previous.length - 1; index >= 0; index--) {
				var pos = origin.offset(lantern.offsets[index]);
				previous[index] = level.getBlockState(pos);
				if (!level.setBlock(pos, state.setValue(lantern.part(), index), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE)) {
					for (int undo = index + 1; undo < previous.length; undo++) {
						level.setBlock(origin.offset(lantern.offsets[undo]), previous[undo], UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
					}
					return false;
				}
			}
			for (BlockPos offset : lantern.offsets) {
				level.updateNeighborsAt(origin.offset(offset), lantern);
			}
			return true;
		}
	}
}
