package top.ctnstudio.yearecho.world.block.decoration;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.decoration.HomeDecoration;
import top.ctnstudio.yearecho.common.decoration.Ink;
import top.ctnstudio.yearecho.common.decoration.PaperRun;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.world.blockentity.decoration.PaperEntity;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;

public class PaperBlock extends Block implements EntityBlock {
	public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
	public static final BooleanProperty SPECIAL = BooleanProperty.create("special");
	private static final MapCodec<PaperBlock> CODEC = simpleCodec(PaperBlock::new);

	public PaperBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(SPECIAL, false));
	}

	public static Direction face(BlockState state) {
		return state.getValue(((PaperBlock) state.getBlock()).facing());
	}

	public static Direction along(BlockState state) {
		return state.is(YearEchoBlocks.COUPLET_BANNER.get()) ? face(state).getCounterClockWise() : Direction.DOWN;
	}

	public static boolean matches(BlockState state, BlockState other) {
		return state.hasProperty(PART) && other.is(state.getBlock()) && face(state) == face(other);
	}

	public static int part(boolean before, boolean after) {
		return before == after ? 1 : before ? 2 : 0;
	}

	public static BlockState refresh(BlockState state, LevelReader level, BlockPos pos) {
		Direction face = face(state);
		BlockPos back = pos.relative(face.getOpposite());
		BlockState support = level.getBlockState(back);
		boolean special = HomeDecoration.chestFront(support, face)
				|| (support.getBlock() instanceof DoorBlock || support.getBlock() instanceof TrapDoorBlock)
				&& !support.isFaceSturdy(level, back, face);
		state = state.setValue(SPECIAL, special);
		if (state.hasProperty(PART)) {
			Direction step = along(state);
			boolean before = matches(state, level.getBlockState(pos.relative(step.getOpposite())));
			boolean after = matches(state, level.getBlockState(pos.relative(step)));
			state = state.setValue(PART, part(before, after));
		}
		return state;
	}

	@Override
	protected MapCodec<? extends PaperBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BlockStateProperties.FACING, TURN, SPECIAL);
	}

	private Property<Direction> facing() {
		return this instanceof Strip || this instanceof DoorPrintBlock ? BlockStateProperties.HORIZONTAL_FACING : BlockStateProperties.FACING;
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (this instanceof Strip && face.getAxis().isVertical()) {
			return null;
		}
		BlockState state = defaultBlockState().setValue(facing(), face);
		if (!(this instanceof Strip)) {
			state = state.setValue(TURN, 0);
		}
		return refresh(state, context.getLevel(), context.getClickedPos());
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		if (placer instanceof ServerPlayer player) {
			int length = state.hasProperty(PART) ? Ink.tiles(PaperItem.read(stack)).size() : 1;
			HomeDecoration.placed(player, level, pos, state, length);
		}
	}

	@Override
	public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction face = face(state);
		BlockPos back = pos.relative(face.getOpposite());
		BlockState support = level.getBlockState(back);
		return state.is(YearEchoBlocks.FU.get()) && HomeDecoration.chestFront(support, face)
				|| support.isFaceSturdy(level, back, face) || support.getBlock() instanceof TrapDoorBlock
				|| support.getBlock() instanceof DoorBlock && face.getAxis().isHorizontal();
	}

	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
	                              BlockPos pos, BlockPos neighborPos) {
		if (this instanceof DoorPrintBlock && !DoorPrintBlock.onChest(state) && direction == DoorPrintBlock.partnerDirection(state)) {
			return DoorPrintBlock.updatePartner(state, neighbor);
		}
		if (direction == face(state).getOpposite()) {
			if (!canSurvive(state, level, pos)) {
				return Blocks.AIR.defaultBlockState();
			}
			if (level.getBlockEntity(pos) instanceof PaperEntity paper) {
				paper.invalidateSurface();
			}
		} else {
			if (!state.hasProperty(PART) || direction.getAxis() != along(state).getAxis()) {
				return state;
			}
		}
		return refresh(state, level, pos);
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (state.getValue(SPECIAL) && HomeDecoration.chestFront(level.getBlockState(pos.relative(face(state).getOpposite())), face(state))) {
			return switch (face(state)) {
				case NORTH -> box(4, 0, 14, 12, 8, 16);
				case SOUTH -> box(4, 0, 0, 12, 8, 2);
				case WEST -> box(14, 0, 4, 16, 8, 12);
				case EAST -> box(0, 0, 4, 2, 8, 12);
				default -> throw new IllegalStateException("Vertical chest front");
			};
		}
		if (!(this instanceof Strip)) {
			return switch (face(state)) {
				case NORTH -> box(4, 4, 14, 12, 12, 16);
				case SOUTH -> box(4, 4, 0, 12, 12, 2);
				case WEST -> box(14, 4, 4, 16, 12, 12);
				case EAST -> box(0, 4, 4, 2, 12, 12);
				case UP -> box(4, 0, 4, 12, 2, 12);
				case DOWN -> box(4, 14, 4, 12, 16, 12);
			};
		}
		return switch (face(state)) {
			case NORTH -> box(0, 0, 14, 16, 16, 16);
			case SOUTH -> box(0, 0, 0, 16, 16, 2);
			case WEST -> box(14, 0, 0, 16, 16, 16);
			case EAST -> box(0, 0, 0, 2, 16, 16);
			case UP -> box(0, 0, 0, 16, 2, 16);
			case DOWN -> box(0, 14, 0, 16, 16, 16);
		};
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new PaperEntity(pos, state);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.getMainHandItem().isEmpty() || !player.mayBuild()) {
			return InteractionResult.PASS;
		}
		if (this instanceof DoorPrintBlock) {
			return DoorPrintBlock.flip(state, level, pos, player);
		}
		if (!state.hasProperty(TURN)) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide()) {
			BlockState rotated = state.setValue(TURN, (state.getValue(TURN) + 1) % 4);
			if (!level.setBlockAndUpdate(pos, rotated)) {
				return InteractionResult.PASS;
			}
			if (rotated.is(YearEchoBlocks.FU.get()) && player instanceof ServerPlayer serverPlayer) {
				if (rotated.getValue(TURN) == 2) {
					FestivalProgress.trigger(serverPlayer, "upside_down_fu");
					HomeDecoration.chestBlessing(level, pos, face(rotated));
				} else {
					if (rotated.getValue(TURN) == 0) {
						HomeDecoration.placed(serverPlayer, level, pos, rotated, 1);
					}
				}
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (player.isCreative() && this instanceof DoorPrintBlock) {
			DoorPrintBlock.preventCreativeDrop(level, pos, state);
		} else {
			if (player.isCreative() && !player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof PaperEntity paper) {
				PaperRun.collect(level, pos, state, paper, player);
			}
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
		if (blockEntity instanceof PaperEntity paper && PaperRun.collect(level, pos, state, paper, player)) {
			return;
		}
		super.playerDestroy(level, player, pos, state, blockEntity, tool);
	}

	public static class Strip extends PaperBlock {
		private static final MapCodec<Strip> CODEC = simpleCodec(Strip::new);

		public Strip(Properties properties) {
			super(properties);
		}

		@Override
		protected MapCodec<Strip> codec() {
			return CODEC;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(BlockStateProperties.HORIZONTAL_FACING, PART, SPECIAL);
		}
	}
}
