package top.ctnstudio.yearecho.common.gameplay.granular;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 放置在世界中的簸箕及其标识和内容物。
 */
public final class GrainCell extends BlockEntity {
	private static final Map<Level, Set<BlockPos>> CLIENT_PANS = new WeakHashMap<>();
	private GrainSnapshot cargo = GrainSnapshot.EMPTY;
	private boolean taken;
	private int key;

	public GrainCell(BlockPos pos, BlockState state) {
		super(YearEchoBlockEntityTypes.GRAIN_CELL.get(), pos, state);
		key = (pos.hashCode() & 0x7fffff) + 1;
	}

	public static Set<BlockPos> pans(Level level) {
		return CLIENT_PANS.getOrDefault(level, Set.of());
	}

	public GrainSnapshot cargo() {
		return cargo;
	}

	public void cargo(GrainSnapshot cargo) {
		if (this.cargo.equals(cargo)) {
			return;
		}
		this.cargo = cargo;
		identify(key);
	}

	public int key() {
		return key;
	}

	boolean taken() {
		return taken;
	}

	boolean takePan(ServerLevel server) {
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

	public void identify(int id) {
		if (id > 0) {
			key = id;
		}
		setChanged();
		if (level instanceof ServerLevel server) {
			server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	public void onLoad() {
		super.onLoad();
		if (level instanceof ServerLevel server) {
			server.scheduleTick(worldPosition, getBlockState().getBlock(), 3);
		} else if (level != null && level.isClientSide) {
			CLIENT_PANS.computeIfAbsent(level, ignored -> new HashSet<>()).add(worldPosition);
		}
	}

	@Override
	public void setRemoved() {
		if (level != null && level.isClientSide && CLIENT_PANS.containsKey(level)) {
			CLIENT_PANS.get(level).remove(worldPosition);
		}
		super.setRemoved();
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (!cargo.empty()) {
			tag.put("PanLoad", cargo.save());
		}
		tag.putInt("Key", key);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		cargo = GrainSnapshot.load(tag.getCompound("PanLoad"), true);
		if (tag.getInt("Key") > 0) {
			key = tag.getInt("Key");
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
