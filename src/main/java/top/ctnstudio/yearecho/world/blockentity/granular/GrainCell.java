package top.ctnstudio.yearecho.world.blockentity.granular;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 记录放置的簸箕位置，供客户端定位清理范围。
 */
public class GrainCell extends BlockEntity {
	private static final Map<Level, Set<BlockPos>> CLIENT_PANS = new WeakHashMap<>();
	private boolean taken;

	public GrainCell(BlockPos pos, BlockState state) {
		super(YearEchoBlockEntityTypes.GRAIN_CELL.get(), pos, state);
	}

	public static Set<BlockPos> pans(Level level) {
		return CLIENT_PANS.getOrDefault(level, Set.of());
	}

	public boolean taken() {
		return taken;
	}

	public boolean takePan(ServerLevel server) {
		if (taken || isRemoved()) {
			return false;
		}
		taken = true;
		if (server.removeBlock(worldPosition, false)) {
			return true;
		}
		taken = false;
		return false;
	}

	@Override
	public void onLoad() {
		super.onLoad();
		if (level instanceof ServerLevel server) {
			server.scheduleTick(worldPosition, getBlockState().getBlock(), 3);
		} else {
			if (level != null && level.isClientSide) {
				CLIENT_PANS.computeIfAbsent(level, ignored -> new HashSet<>()).add(worldPosition);
			}
		}
	}

	@Override
	public void setRemoved() {
		if (level != null && level.isClientSide && CLIENT_PANS.containsKey(level)) {
			CLIENT_PANS.get(level).remove(worldPosition);
		}
		super.setRemoved();
	}
}
