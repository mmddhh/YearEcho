package top.ctnstudio.yearecho.common.decoration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.world.block.decoration.DoorPrintBlock;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;
import top.ctnstudio.yearecho.world.blockentity.decoration.PaperEntity;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;

import java.util.ArrayList;
import java.util.List;

public class PaperRun {
	public final BlockPos start;
	public final BlockState state;
	public final List<String> tiles;
	private final Direction step;

	private PaperRun(BlockPos start, BlockState state, List<String> tiles) {
		this.start = start;
		this.state = state;
		this.tiles = List.copyOf(tiles);
		this.step = PaperBlock.along(state);
	}

	public static @Nullable PaperRun find(Level level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof PaperEntity paper) || paper.getBlockState().is(YearEchoBlocks.FU.get())
				|| paper.getBlockState().getBlock() instanceof DoorPrintBlock) {
			return null;
		}
		return scan(level, pos, paper.getBlockState(), paper);
	}

	public static boolean copyArtwork(PaperEntity paper, ItemStack result) {
		Level level = paper.getLevel();
		if (level == null || !(result.getItem() instanceof PaperItem)) {
			return false;
		}
		PaperRun run = find(level, paper.getBlockPos());
		if (run == null || run.tiles.stream().allMatch(String::isEmpty)) {
			return false;
		}
		PaperItem.write(result, String.join(".", run.tiles));
		return true;
	}

	private static @Nullable PaperRun scan(Level level, BlockPos pos, BlockState state, PaperEntity center) {
		Direction step = PaperBlock.along(state);
		int before = count(level, state, pos, step.getOpposite());
		int after = count(level, state, pos, step);
		if (before + after >= Ink.MAX_LENGTH) {
			return null;
		}
		BlockPos start = pos.relative(step, -before);
		List<String> tiles = new ArrayList<>();
		for (int index = 0; index <= before + after; index++) {
			if (index == before) {
				tiles.add(center.ink());
			} else {
				if (level.getBlockEntity(start.relative(step, index)) instanceof PaperEntity tile) {
					tiles.add(tile.ink());
				} else {
					return null;
				}
			}
		}
		return new PaperRun(start, state, tiles);
	}

	public static int count(Level level, BlockState state, BlockPos pos, Direction step) {
		if (!state.hasProperty(PaperBlock.PART)) {
			return 0;
		}
		for (int distance = 1; distance <= Ink.MAX_LENGTH; distance++) {
			BlockPos next = pos.relative(step, distance);
			if (!level.hasChunkAt(next)) {
				return Ink.MAX_LENGTH;
			}
			if (!PaperBlock.matches(state, level.getBlockState(next))) {
				return distance - 1;
			}
		}
		return Ink.MAX_LENGTH;
	}

	public static @Nullable PaperRun editable(Player player, BlockPos pos, int revision) {
		Level level = player.level();
		if (player.distanceToSqr(pos.getCenter()) > 64 || !level.hasChunkAt(pos)
				|| !player.isHolding(YearEchoItems.WRITING_BRUSH.get())) {
			return null;
		}
		PaperRun run = find(level, pos);
		return run != null && run.revision() == revision && run.writable(level, player) ? run : null;
	}

	public static void save(Player player, BlockPos pos, int revision, String data) {
		Level level = player.level();
		if (level.isClientSide() || data.length() > Ink.MAX_DATA) {
			return;
		}
		PaperRun run = editable(player, pos, revision);
		if (run == null) {
			return;
		}
		List<String> tiles = Ink.tiles(data);
		if (tiles.size() != run.tiles.size() || tiles.equals(run.tiles)) {
			return;
		}
		List<PaperEntity> targets = new ArrayList<>(tiles.size());
		for (int index = 0; index < tiles.size(); index++) {
			if (!(level.getBlockEntity(run.start.relative(run.step, index)) instanceof PaperEntity tile)) {
				return;
			}
			targets.add(tile);
		}
		boolean written = false;
		for (int index = 0; index < tiles.size(); index++) {
			if (!written) {
				written = Ink.addsInk(run.tiles.get(index), tiles.get(index));
			}
			targets.get(index).setInk(tiles.get(index));
		}
		if (written && player instanceof ServerPlayer serverPlayer) {
			FestivalProgress.trigger(serverPlayer, "brush_write_couplet");
		}
	}

	public static boolean collect(Level level, BlockPos pos, BlockState state, PaperEntity paper, Player player) {
		if (level.isClientSide() || state.is(YearEchoBlocks.FU.get()) || state.getBlock() instanceof DoorPrintBlock) {
			return false;
		}
		PaperRun run = player.isShiftKeyDown() ? null : scan(level, pos, state, paper);
		if (run == null || !run.writable(level, player)) {
			run = new PaperRun(pos, state, List.of(paper.ink()));
		}
		if (run.tiles.stream().allMatch(String::isEmpty)) {
			return false;
		}
		for (int index = 0; index < run.tiles.size(); index++) {
			BlockPos next = run.start.relative(run.step, index);
			if (!next.equals(pos)) {
				level.removeBlock(next, false);
			}
		}
		ItemStack drop = new ItemStack(state.getBlock());
		PaperItem.write(drop, String.join(".", run.tiles));
		Block.popResource(level, pos, drop);
		return true;
	}

	public int revision() {
		return 31 * (31 * start.hashCode() + Block.getId(state)) + tiles.hashCode();
	}

	private boolean writable(Level level, Player player) {
		if (!player.mayBuild() || player.isSpectator()) {
			return false;
		}
		for (int index = 0; index < tiles.size(); index++) {
			BlockPos pos = start.relative(step, index);
			if (!level.mayInteract(player, pos) || !level.getWorldBorder().isWithinBounds(pos)) {
				return false;
			}
		}
		return true;
	}
}
