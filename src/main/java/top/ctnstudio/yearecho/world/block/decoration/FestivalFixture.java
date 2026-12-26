package top.ctnstudio.yearecho.world.block.decoration;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;

public abstract class FestivalFixture extends Block implements EntityBlock {
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
	public static final IntegerProperty COUNT = IntegerProperty.create("incense", 0, 3);

	protected FestivalFixture(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LIT, false));
	}

	public static int light(BlockState state) {
		if (!state.getValue(LIT)) {
			return 0;
		}
		if (state.hasProperty(COUNT)) {
			return state.getValue(COUNT) * 5;
		}
		return state.hasProperty(POWERED) ? 15 : 5;
	}

	private static void ember(Level level, BlockPos pos, Direction direction, double offset, double height) {
		double horizontal = pos.getX() + 0.5 + direction.getStepX() * offset;
		double depth = pos.getZ() + 0.5 + direction.getStepZ() * offset;
		level.addParticle(ParticleTypes.SMOKE, horizontal, pos.getY() + height, depth, 0, 0.015, 0);
		level.addParticle(ParticleTypes.SMALL_FLAME, horizontal, pos.getY() + height, depth, 0, 0, 0);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		if (placer instanceof ServerPlayer player && (state.is(YearEchoBlocks.RED_LANTERN.get())
				|| state.is(YearEchoBlocks.MEDIUM_RED_LANTERN.get()) || state.is(YearEchoBlocks.LARGE_RED_LANTERN.get()))) {
			FestivalProgress.trigger(player, "hang_lantern");
		}
	}

	@Override
	public RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new Display(pos, state);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT) || state.hasProperty(POWERED)) {
			return;
		}
		if (state.hasProperty(COUNT)) {
			Direction right = state.getValue(BlockStateProperties.HORIZONTAL_FACING).getCounterClockWise();
			for (int index = 0; index < state.getValue(COUNT); index++) {
				double offset = index == 0 ? 0 : index == 1 ? -0.1862 : 0.1862;
				ember(level, pos, right, offset, index == 0 ? 1.1 : 0.8976);
			}
		} else {
			Direction face = state.getValue(BlockStateProperties.FACING);
			ember(level, pos, face, face == Direction.UP ? 0 : -0.13 - Stick.WALL_INSET, face == Direction.UP ? 0.8125 : 0.89);
		}
	}

	public static class Display extends BlockEntity {
		public Display(BlockPos pos, BlockState state) {
			super(YearEchoBlockEntityTypes.FESTIVAL_FIXTURE.get(), pos, state);
		}

		public AABB bounds() {
			var box = new AABB(getBlockPos());
			if (!(getBlockState().getBlock() instanceof ClusterLantern cluster)) {
				return box;
			}
			int reach = cluster.size - 1;
			return box.expandTowards(1, 0, 1).expandTowards(1 - reach, -reach, 1 - reach).inflate(0.35);
		}
	}

	public static class Lantern extends FestivalFixture {
		private static final MapCodec<Lantern> CODEC = simpleCodec(Lantern::new);
		private static final VoxelShape SHAPE = box(2, 0, 2, 14, 16, 14);

		public Lantern(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(POWERED, false));
		}

		@Override
		protected MapCodec<Lantern> codec() {
			return CODEC;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(BlockStateProperties.HORIZONTAL_FACING, LIT, POWERED);
		}

		@Override
		public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
			if (context.getClickedFace() != Direction.DOWN) {
				return null;
			}
			boolean powered = context.getLevel().hasNeighborSignal(context.getClickedPos());
			BlockState state = defaultBlockState()
					.setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite())
					.setValue(POWERED, powered).setValue(LIT, powered);
			return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
		}

		@Override
		public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
			return Block.canSupportCenter(level, pos.above(), Direction.DOWN);
		}

		@Override
		public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
		                              BlockPos pos, BlockPos neighborPos) {
			return direction == Direction.UP
					&& !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
		}

		@Override
		public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos changed, boolean moved) {
			if (level.isClientSide()) {
				return;
			}
			boolean powered = level.hasNeighborSignal(pos);
			if (powered != state.getValue(POWERED)) {
				level.setBlockAndUpdate(pos, state.setValue(POWERED, powered).setValue(LIT, powered));
			}
		}

		@Override
		public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return SHAPE;
		}
	}

	public static class Burner extends FestivalFixture {
		private static final MapCodec<Burner> CODEC = simpleCodec(Burner::new);
		private static final VoxelShape BODY = box(1, 0, 1, 15, 6, 15);
		private static final VoxelShape WITH_STICKS = Shapes.or(BODY, box(5, 6, 6, 11, 17, 10));

		public Burner(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(COUNT, 0));
		}

		@Override
		protected MapCodec<Burner> codec() {
			return CODEC;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(BlockStateProperties.HORIZONTAL_FACING, LIT, COUNT);
		}

		@Override
		public BlockState getStateForPlacement(BlockPlaceContext context) {
			return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
		}

		@Override
		public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return state.getValue(COUNT) == 0 ? BODY : WITH_STICKS;
		}

		@Override
		public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return BODY;
		}
	}

	public static class Stick extends FestivalFixture {
		public static final double WALL_INSET = 1.0 / 16.0;
		private static final MapCodec<Stick> CODEC = simpleCodec(Stick::new);
		private static final VoxelShape UPRIGHT = box(6, 0, 6, 10, 13, 10);
		private static final VoxelShape NORTH = box(6, 2, 9, 10, 16, 16).move(0, 0, WALL_INSET);
		private static final VoxelShape SOUTH = box(6, 2, 0, 10, 16, 7).move(0, 0, -WALL_INSET);
		private static final VoxelShape EAST = box(0, 2, 6, 7, 16, 10).move(-WALL_INSET, 0, 0);
		private static final VoxelShape WEST = box(9, 2, 6, 16, 16, 10).move(WALL_INSET, 0, 0);

		public Stick(Properties properties) {
			super(properties);
			registerDefaultState(defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
		}

		@Override
		protected MapCodec<Stick> codec() {
			return CODEC;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(BlockStateProperties.FACING, LIT);
		}

		@Override
		public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
			Direction face = context.getClickedFace();
			if (face == Direction.DOWN) {
				return null;
			}
			return defaultBlockState().setValue(BlockStateProperties.FACING, face)
					.setValue(LIT, IncenseItem.isLit(context.getItemInHand()));
		}

		@Override
		public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
			Direction face = state.getValue(BlockStateProperties.FACING);
			BlockPos support = pos.relative(face.getOpposite());
			return face == Direction.UP ? Block.canSupportCenter(level, support, face)
					: face != Direction.DOWN && level.getBlockState(support).isFaceSturdy(level, support, face);
		}

		@Override
		public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
		                              BlockPos pos, BlockPos neighborPos) {
			return direction == state.getValue(BlockStateProperties.FACING).getOpposite() && !canSurvive(state, level, pos)
					? Blocks.AIR.defaultBlockState() : state;
		}

		@Override
		public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return switch (state.getValue(BlockStateProperties.FACING)) {
				case NORTH -> NORTH;
				case SOUTH -> SOUTH;
				case EAST -> EAST;
				case WEST -> WEST;
				default -> UPRIGHT;
			};
		}
	}
}
