package top.ctnstudio.yearecho.common.entity.festival;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class NianField {
	private static final int RADIUS = 8;
	private static final int SNOW_TICKS = 200;
	private static final int[] SURFACE_HEIGHTS = {1, 0, -1, -2, -3, -4, -5, 2, 3, 4};
	private final List<BlockPos> kitchens = new ArrayList<>();
	private final List<BlockPos> columns = new ArrayList<>();
	private final Map<BlockPos, Integer> placed = new LinkedHashMap<>();
	private BlockPos center = BlockPos.ZERO;
	private int snowTicks;

	private static boolean matches(BlockState state, int layers) {
		return layers == 9 ? state.is(Blocks.POWDER_SNOW)
				: state.is(Blocks.SNOW) && state.getValue(SnowLayerBlock.LAYERS) == layers;
	}

	void cook(ServerLevel level, BlockPos origin, int remaining) {
		if (remaining % 20 == 0 || kitchens.isEmpty() && remaining % 10 == 0) {
			kitchens.clear();
			for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-8, -4, -8), origin.offset(8, 4, 8))) {
				if (!level.hasChunkAt(pos) || !level.getBlockState(pos).hasBlockEntity()) {
					continue;
				}
				var block = level.getBlockEntity(pos);
				if (block instanceof AbstractFurnaceBlockEntity || block instanceof CampfireBlockEntity) {
					kitchens.add(pos.immutable());
				}
			}
		}
		for (BlockPos pos : kitchens) {
			if (!level.hasChunkAt(pos) || !pos.closerThan(origin, 10)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (!state.hasProperty(BlockStateProperties.LIT) || !state.getValue(BlockStateProperties.LIT)) {
				continue;
			}
			var block = level.getBlockEntity(pos);
			if (block instanceof AbstractFurnaceBlockEntity furnace) {
				AbstractFurnaceBlockEntity.serverTick(level, pos, state, furnace);
			} else {
				if (block instanceof CampfireBlockEntity fire) {
					CampfireBlockEntity.cookTick(level, pos, state, fire);
				}
			}
		}
	}

	boolean snowingAt(BlockPos pos) {
		return snowTicks > 0 && Math.abs(pos.getX() - center.getX()) <= RADIUS
				&& Math.abs(pos.getZ() - center.getZ()) <= RADIUS && Math.abs(pos.getY() - center.getY()) <= 5;
	}

	void snow(ServerLevel level, BlockPos origin) {
		if (snowTicks > 0 || !placed.isEmpty()) {
			return;
		}
		center = origin;
		snowTicks = SNOW_TICKS;
		columns.clear();
		for (BlockPos column : BlockPos.betweenClosed(origin.offset(-RADIUS, 0, -RADIUS), origin.offset(RADIUS, 0, RADIUS))) {
			if (!level.hasChunkAt(column)) {
				continue;
			}
			// 优先选择战斗位置下方的地面，避免把上方屋顶当成落点。
			for (int y : SURFACE_HEIGHTS) {
				BlockPos pos = column.above(y).immutable();
				BlockState state = level.getBlockState(pos);
				if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK)) {
					level.setBlockAndUpdate(pos, Blocks.POWDER_SNOW.defaultBlockState());
					columns.add(pos.above());
					break;
				}
				if (state.getBlock() instanceof CropBlock || state.is(BlockTags.CROPS) || state.is(Blocks.NETHER_WART)) {
					columns.add(pos);
					break;
				}
				if (state.isAir() || !state.isFaceSturdy(level, pos, Direction.UP)) {
					continue;
				}
				if (level.getBlockState(pos.above()).isAir()) {
					columns.add(pos.above());
					break;
				}
			}
		}
	}

	void tick(ServerLevel level) {
		if (snowTicks <= 0) {
			melt(level, 5);
			return;
		}
		if (--snowTicks % 3 == 0) {
			level.sendParticles(ParticleTypes.SNOWFLAKE, center.getX() + 0.5, center.getY() + 4, center.getZ() + 0.5, 90, 5, 1, 5, 0.04);
		}
		for (int i = 0; i < 24 && !columns.isEmpty(); i++) {
			BlockPos pos = columns.get(level.getRandom().nextInt(columns.size()));
			if (!level.hasChunkAt(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.NETHER_WART)) {
				int age = state.getValue(NetherWartBlock.AGE);
				if (age < NetherWartBlock.MAX_AGE && level.getRandom().nextInt(4) == 0) {
					level.setBlockAndUpdate(pos, state.setValue(NetherWartBlock.AGE, age + 1));
				}
			} else {
				if (state.getBlock() instanceof BonemealableBlock crop && (state.is(BlockTags.CROPS) || crop instanceof CropBlock)) {
					if (level.getRandom().nextInt(4) == 0 && crop.isValidBonemealTarget(level, pos, state)) {
						crop.performBonemeal(level, level.getRandom(), pos, state);
					}
				} else {
				if (placed.getOrDefault(pos, 0) >= 8) {
						if (matches(state, placed.get(pos))) {
							accumulate(level, pos.above());
						}
					} else {
						accumulate(level, pos);
					}
			}
			}
		}
	}

	private void accumulate(ServerLevel level, BlockPos pos) {
		int layers = placed.getOrDefault(pos, 0);
		BlockState state = level.getBlockState(pos);
		if (layers >= 8 || (layers == 0 ? !state.isAir() : !matches(state, layers))) {
			return;
		}
		int next = layers + 1;
		if (next == 8 && level.getRandom().nextInt(100) < 66) {
			next = 9;
		}
		BlockState snow = next == 9 ? Blocks.POWDER_SNOW.defaultBlockState()
				: Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, next);
		if (snow.canSurvive(level, pos) && level.setBlockAndUpdate(pos, snow)) {
			placed.put(pos, next);
		}
	}

	void finish(ServerLevel level) {
		snowTicks = 0;
		melt(level, Integer.MAX_VALUE);
		melt(level, Integer.MAX_VALUE);
	}

	private void melt(ServerLevel level, int budget) {
		var iterator = placed.entrySet().iterator();
		while (iterator.hasNext() && budget > 0) {
			var entry = iterator.next();
			BlockPos pos = entry.getKey();
			if (placed.containsKey(pos.above()) || !level.hasChunkAt(pos)) {
				continue;
			}
			if (matches(level.getBlockState(pos), entry.getValue())) {
				level.removeBlock(pos, false);
			}
			iterator.remove();
			budget--;
		}
	}

	void save(CompoundTag tag) {
		tag.putLong("SnowCenter", center.asLong());
		tag.putInt("SnowTicks", snowTicks);
		int[] data = new int[placed.size() * 4];
		int i = 0;
		for (var entry : placed.entrySet()) {
			BlockPos pos = entry.getKey();
			data[i++] = pos.getX();
			data[i++] = pos.getY();
			data[i++] = pos.getZ();
			data[i++] = entry.getValue();
		}
		tag.putIntArray("FestivalSnow", data);
		int[] positions = new int[columns.size() * 3];
		i = 0;
		for (BlockPos pos : columns) {
			positions[i++] = pos.getX();
			positions[i++] = pos.getY();
			positions[i++] = pos.getZ();
		}
		tag.putIntArray("SnowColumns", positions);
	}

	void load(CompoundTag tag) {
		center = BlockPos.of(tag.getLong("SnowCenter"));
		snowTicks = tag.getInt("SnowTicks");
		int[] data = tag.getIntArray("FestivalSnow");
		placed.clear();
		for (int i = 0; i + 3 < data.length; i += 4) {
			placed.put(new BlockPos(data[i], data[i + 1], data[i + 2]), data[i + 3]);
		}
		columns.clear();
		int[] positions = tag.getIntArray("SnowColumns");
		for (int i = 0; i + 2 < positions.length; i += 3) {
			columns.add(new BlockPos(positions[i], positions[i + 1], positions[i + 2]));
		}
	}
}
