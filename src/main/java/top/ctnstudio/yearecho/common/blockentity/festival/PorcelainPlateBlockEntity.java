package top.ctnstudio.yearecho.common.blockentity.festival;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;

public final class PorcelainPlateBlockEntity extends BlockEntity {
	private ItemStack displayedItem = ItemStack.EMPTY;
	private float itemYaw;

	public PorcelainPlateBlockEntity(BlockPos pos, BlockState state) {
		super(YearEchoBlockEntityTypes.PORCELAIN_PLATE.get(), pos, state);
	}

	public boolean isEmpty() {
		return displayedItem.isEmpty();
	}

	public ItemStack getDisplayedItem() {
		return displayedItem;
	}

	public float getItemYaw() {
		return itemYaw;
	}

	public void display(ItemStack item, float yaw) {
		displayedItem = item;
		itemYaw = yaw;
		setChanged();
		level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
	}

	public ItemStack takeItem() {
		ItemStack item = displayedItem;
		display(ItemStack.EMPTY, 0);
		return item;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.put("Item", displayedItem.saveOptional(registries));
		tag.putFloat("Yaw", itemYaw);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		displayedItem = ItemStack.parseOptional(registries, tag.getCompound("Item"));
		itemYaw = tag.getFloat("Yaw");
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
