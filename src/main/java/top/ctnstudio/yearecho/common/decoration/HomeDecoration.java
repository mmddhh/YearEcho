package top.ctnstudio.yearecho.common.decoration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.world.block.decoration.DoorPrintBlock;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF;

public class HomeDecoration {
	private static final int WARD_RADIUS = 8;
	private static final int WARD_INTERVAL = 10;

	public static boolean chestFront(BlockState state, Direction face) {
		return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.FACING) == face;
	}

	public static void chestBlessing(Level level, BlockPos pos, Direction face) {
		if (level instanceof ServerLevel server && chestFront(level.getBlockState(pos.relative(face.getOpposite())), face)) {
			Vec3 center = pos.getCenter().add(-0.4 * face.getStepX(), -0.2, -0.4 * face.getStepZ());
			server.sendParticles(ParticleTypes.HAPPY_VILLAGER, center.x, center.y, center.z, 12, 0.18, 0.16, 0.18, 0.02);
		}
	}

	public static void placed(ServerPlayer player, Level level, BlockPos pos, BlockState state, int length) {
		Direction face = PaperBlock.face(state);
		if (!face.getAxis().isHorizontal()) {
			return;
		}
		if (DoorPrintBlock.onChest(state)) {
			chestBlessing(level, pos, face);
		} else {
			if (state.getBlock() instanceof DoorPrintBlock) {
				BlockPos lower = state.getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
				if (activeWard(level, lower, face)) {
					FestivalProgress.trigger(player, "door_god_ward");
				}
			} else {
			if (state.is(YearEchoBlocks.FU.get()) || state.hasProperty(PaperBlock.PART)) {
					Direction step = PaperBlock.along(state);
					for (int index = 0; index < length; index++) {
						BlockPos tile = pos.relative(step, index);
						if (!paper(level, tile, state.getBlock(), face)) {
							break;
						}
						if (completesEntrance(level, tile, state, face)) {
							FestivalProgress.trigger(player, "decorate_home");
							return;
						}
					}
				}
		}
		}
	}

	private static boolean paper(Level level, BlockPos pos, Block block, Direction face) {
		if (!level.hasChunkAt(pos)) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		return state.is(block) && PaperBlock.face(state) == face;
	}

	private static boolean completesEntrance(Level level, BlockPos tile, BlockState state, Direction face) {
		Direction side = face.getClockWise();
		if (state.is(YearEchoBlocks.COUPLET_BANNER.get())) {
			return entrance(level, tile.below(2), face);
		}
		for (int height = 0; height <= 1; height++) {
			BlockPos base = tile.below(height);
			if (state.is(YearEchoBlocks.FU.get())) {
				if (entrance(level, base, face)) {
					return true;
				}
			} else {
				if (entrance(level, base.relative(side), face) || entrance(level, base.relative(side.getOpposite()), face)) {
					return true;
				}
			}
		}
		return false;
	}

	// 原点位于纸面层，在任意一扇门的下半部前方。
	private static boolean entrance(Level level, BlockPos origin, Direction face) {
		BlockPos door = origin.relative(face.getOpposite());
		if (!doorAt(level, door, face)) {
			return false;
		}
		Direction side = partnerSide(level.getBlockState(door));
		boolean pair = doubleDoor(level, door, side);
		BlockPos end = pair ? origin.relative(side) : origin;
		return vertical(level, origin.relative(side.getOpposite()), face) && vertical(level, end.relative(side), face)
				&& (banner(level, origin, face) || pair && banner(level, end, face))
				&& (uprightFu(level, origin, face) || pair && uprightFu(level, end, face));
	}

	private static boolean vertical(Level level, BlockPos pos, Direction face) {
		Block strip = YearEchoBlocks.VERTICAL_COUPLET.get();
		return paper(level, pos, strip, face) || paper(level, pos.above(), strip, face);
	}

	private static boolean banner(Level level, BlockPos pos, Direction face) {
		return paper(level, pos.above(2), YearEchoBlocks.COUPLET_BANNER.get(), face);
	}

	private static boolean uprightFu(Level level, BlockPos pos, Direction face) {
		for (int height = 0; height <= 1; height++) {
			BlockPos tile = pos.above(height);
			if (paper(level, tile, YearEchoBlocks.FU.get(), face) && level.getBlockState(tile).getValue(PaperBlock.TURN) == 0) {
				return true;
			}
		}
		return false;
	}

	private static boolean doorAt(Level level, BlockPos pos, Direction face) {
		if (!level.hasChunkAt(pos)) {
			return false;
		}
		BlockState door = level.getBlockState(pos);
		if (!(door.getBlock() instanceof DoorBlock) || door.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER
				|| door.getValue(DoorBlock.FACING).getAxis() != face.getAxis()) {
			return false;
		}
		BlockState upper = level.getBlockState(pos.above());
		return upper.is(door.getBlock()) && upper.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER
				&& upper.getValue(DoorBlock.FACING) == door.getValue(DoorBlock.FACING)
				&& upper.getValue(DoorBlock.HINGE) == door.getValue(DoorBlock.HINGE);
	}

	private static Direction partnerSide(BlockState door) {
		Direction facing = door.getValue(DoorBlock.FACING);
		return door.getValue(DoorBlock.HINGE) == DoorHingeSide.LEFT ? facing.getClockWise() : facing.getCounterClockWise();
	}

	private static boolean doubleDoor(Level level, BlockPos door, Direction side) {
		BlockState first = level.getBlockState(door);
		BlockPos other = door.relative(side);
		if (!doorAt(level, other, first.getValue(DoorBlock.FACING))) {
			return false;
		}
		BlockState second = level.getBlockState(other);
		return second.getValue(DoorBlock.FACING) == first.getValue(DoorBlock.FACING)
				&& partnerSide(second) == side.getOpposite();
	}

	private static boolean print(Level level, BlockPos pos, Block block, Direction face) {
		return paper(level, pos, block, face) && paper(level, pos.above(), block, face)
				&& level.getBlockState(pos).getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
				&& level.getBlockState(pos.above()).getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
	}

	private static boolean activeWard(Level level, BlockPos lower, Direction face) {
		BlockPos door = lower.relative(face.getOpposite());
		if (!doorAt(level, door, face)) {
			return false;
		}
		Direction side = partnerSide(level.getBlockState(door));
		if (print(level, lower, YearEchoBlocks.ZHONG_KUI_PRINT.get(), face)) {
			BlockPos left = door.relative(side);
			BlockPos right = door.relative(side.getOpposite());
			return level.hasChunkAt(left) && level.hasChunkAt(right) && !doorAt(level, left, face) && !doorAt(level, right, face);
		}
		if (!doubleDoor(level, door, side)) {
			return false;
		}
		BlockPos partner = lower.relative(side);
		Block qin = YearEchoBlocks.QIN_QIONG_PRINT.get();
		Block yuchi = YearEchoBlocks.YUCHI_GONG_PRINT.get();
		return print(level, lower, qin, face) && print(level, partner, yuchi, face)
				|| print(level, lower, yuchi, face) && print(level, partner, qin, face);
	}

	// 即使两张门神画像互换位置，每对有效门神也只由一扇门的下半部执行更新。
	public static boolean wardAnchor(BlockState state) {
		return state.is(YearEchoBlocks.QIN_QIONG_PRINT.get()) || state.is(YearEchoBlocks.ZHONG_KUI_PRINT.get());
	}

	public static void tickWard(Level level, BlockPos pos, BlockState state) {
		if ((level.getGameTime() + pos.hashCode()) % WARD_INTERVAL != 0) {
			return;
		}
		Direction face = PaperBlock.face(state);
		if (!activeWard(level, pos, face)) {
			return;
		}
		Vec3 center = pos.relative(face.getOpposite()).getCenter();
		AABB area = new AABB(center, center).inflate(WARD_RADIUS, 4, WARD_RADIUS);
		for (Mob mob : level.getEntitiesOfClass(Mob.class, area, target -> target instanceof Enemy && target.isAlive()
				&& !target.isNoAi() && target.isPushable() && !target.isPassenger())) {
			Vec3 away = mob.position().subtract(center).multiply(1, 0, 1);
			if (away.lengthSqr() > WARD_RADIUS * WARD_RADIUS) {
				continue;
			}
			if (away.lengthSqr() < 0.001) {
				away = new Vec3(face.getStepX(), 0, face.getStepZ());
			}
			Vec3 direction = away.normalize();
			mob.setTarget(null);
			mob.getNavigation().stop();
			mob.push(direction.x * 0.45, 0.08, direction.z * 0.45);
		}
	}
}
