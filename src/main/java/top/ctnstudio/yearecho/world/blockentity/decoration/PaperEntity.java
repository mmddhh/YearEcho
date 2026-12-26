package top.ctnstudio.yearecho.world.blockentity.decoration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.decoration.Ink;
import top.ctnstudio.yearecho.common.decoration.PaperSurface;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;

public class PaperEntity extends BlockEntity {
	private String ink = "";
	private @Nullable PaperSurface cachedSurface;

	public PaperEntity(BlockPos pos, BlockState state) {
		super(YearEchoBlockEntityTypes.PAPER.get(), pos, state);
	}

	public String ink() {
		return ink;
	}

	public void setInk(String value) {
		if (ink.equals(value) || !Ink.valid(value)) {
			return;
		}
		ink = value;
		setChanged();
		if (level != null && !level.isClientSide()) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
		}
	}

	public void invalidateSurface() {
		cachedSurface = null;
	}

	public PaperSurface surface() {
		if (cachedSurface == null || cachedSurface.state != getBlockState()) {
			cachedSurface = PaperSurface.resolve(level, worldPosition, getBlockState());
		}
		return cachedSurface;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putString("Ink", ink);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		String value = tag.getString("Ink");
		ink = Ink.valid(value) ? value : "";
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
