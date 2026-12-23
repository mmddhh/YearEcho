package top.ctnstudio.yearecho.world.block.decoration;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF;
import top.ctnstudio.yearecho.common.decoration.HomeDecoration;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;

public class DoorPrintBlock extends PaperBlock {
	public static final BooleanProperty FLIPPED = BooleanProperty.create("flipped");
	private static final MapCodec<DoorPrintBlock> CODEC = simpleCodec(DoorPrintBlock::new);

	public DoorPrintBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER).setValue(FLIPPED, false));
	}

	public static boolean onChest(BlockState state) {
		return state.hasProperty(Caishen.CHEST) && state.getValue(Caishen.CHEST);
	}

	static Direction partnerDirection(BlockState state) {
		return state.getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
	}

	private static boolean paired(BlockState state, BlockState other) {
		return other.is(state.getBlock()) && !onChest(other) && face(state) == face(other)
				&& state.getValue(DOUBLE_BLOCK_HALF) != other.getValue(DOUBLE_BLOCK_HALF);
	}

	public static boolean place(BlockPlaceContext context, BlockState state) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (onChest(state)) {
			return level.setBlock(pos, state, 11);
		}
		BlockPos partner = pos.relative(partnerDirection(state));
		BlockState previous = level.getBlockState(pos);
		BlockState other = refresh(state.cycle(DOUBLE_BLOCK_HALF), level, partner);
		if (!level.setBlock(pos, state, 11)) {
			return false;
		}
		if (level.setBlock(partner, other, 11)) {
			return true;
		}
		level.setBlock(pos, previous, UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
		return false;
	}

	static BlockState updatePartner(BlockState state, BlockState other) {
		return paired(state, other) ? state.setValue(FLIPPED, other.getValue(FLIPPED)) : Blocks.AIR.defaultBlockState();
	}

	static InteractionResult flip(BlockState state, Level level, BlockPos pos, Player player) {
		if (onChest(state)) {
			return level.isClientSide() || level.setBlockAndUpdate(pos, state.cycle(FLIPPED))
					? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		BlockPos partner = pos.relative(partnerDirection(state));
		if (!paired(state, level.getBlockState(partner)) || !level.mayInteract(player, partner)) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide() && !level.setBlockAndUpdate(pos, state.cycle(FLIPPED))) {
			return InteractionResult.PASS;
		}
		return InteractionResult.SUCCESS;
	}

	static void preventCreativeDrop(Level level, BlockPos pos, BlockState state) {
		if (state.getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER && paired(state, level.getBlockState(pos.below()))) {
			level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
		}
	}

	@Override
	protected MapCodec<? extends DoorPrintBlock> codec() {
		return CODEC;
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || state.getValue(DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER
				|| !HomeDecoration.wardAnchor(state)) {
			return null;
		}
		return (world, pos, print, entity) -> HomeDecoration.tickWard(world, pos, print);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BlockStateProperties.HORIZONTAL_FACING, DOUBLE_BLOCK_HALF, FLIPPED, SPECIAL);
	}

	@Override
	public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction face = face(state);
		BlockPos back = pos.relative(face.getOpposite());
		BlockState support = level.getBlockState(back);
		if (onChest(state)) {
			return HomeDecoration.chestFront(support, face);
		}
		return support.isFaceSturdy(level, back, face) || support.getBlock() instanceof DoorBlock;
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (!face.getAxis().isHorizontal()) {
			return null;
		}
		BlockPos pos = context.getClickedPos();
		Level level = context.getLevel();
		BlockState state = defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, face);
		if (this instanceof Caishen && HomeDecoration.chestFront(level.getBlockState(pos.relative(face.getOpposite())), face)) {
			state = state.setValue(Caishen.CHEST, true).setValue(SPECIAL, true);
			return PaperItem.canPlaceTile(context, state, pos) ? state : null;
		}
		if (!PaperItem.canPlaceTile(context, state, pos)) {
			return null;
		}
		BlockState support = level.getBlockState(pos.relative(face.getOpposite()));
		boolean upper = support.getBlock() instanceof DoorBlock && support.getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
		if (upper || !PaperItem.canPlaceTile(context, state, pos.above())) {
			if (!PaperItem.canPlaceTile(context, state, pos.below())) {
				return null;
			}
			state = state.setValue(DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
		}
		return refresh(state, level, pos);
	}

	public static class Caishen extends DoorPrintBlock {
		private static final MapCodec<Caishen> CODEC = simpleCodec(Caishen::new);
		private static final BooleanProperty CHEST = BooleanProperty.create("chest");

		public Caishen(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(CHEST, false));
		}

		@Override
		protected MapCodec<Caishen> codec() {
			return CODEC;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			super.createBlockStateDefinition(builder);
			builder.add(CHEST);
		}
	}
}
