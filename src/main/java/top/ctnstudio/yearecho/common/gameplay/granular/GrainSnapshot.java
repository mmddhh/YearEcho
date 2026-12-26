package top.ctnstudio.yearecho.common.gameplay.granular;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import top.ctnstudio.yearecho.world.item.granular.GrainTool;

/**
 * 按材料统计数量的稀疏表。空气条目用来表示装饰纸屑。
 */
public record GrainSnapshot(List<Bin> bins) {
	public static final GrainSnapshot EMPTY = new GrainSnapshot(List.of());
	public static final int CAPACITY = 4096;
	public static final int MAX_BINS = 1024;
	public static final int MAX_TOTAL = 131072;
	private static final int PAPER_LIMIT = 512;
	private static final String CONTENTS = "YearechoLoad";

	public GrainSnapshot {
		bins = List.copyOf(bins);
	}

	public static GrainSnapshot load(CompoundTag tag, boolean vessel) {
		var palette = tag.getList("Palette", Tag.TAG_STRING);
		int[] data = tag.getIntArray("Bins");
		if (palette.size() > MAX_BINS || data.length > MAX_BINS * 3 || data.length % 3 != 0) {
			return EMPTY;
		}
		var states = new BlockState[palette.size()];
		for (int i = 0; i < states.length; i++) {
			var id = ResourceLocation.tryParse(palette.getString(i));
			if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
				states[i] = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
			}
		}
		var bins = new ArrayList<Bin>();
		for (int i = 0; i < data.length; i += 3) {
			int index = data[i + 1];
			if (index < 0 || index >= states.length) {
				return EMPTY;
			}
			if (states[index] != null) {
				bins.add(Bin.unpack(data[i], states[index], data[i + 2]));
			}
		}
		var result = new GrainSnapshot(bins);
		return result.valid(vessel) ? result : EMPTY;
	}

	public static boolean hasLoad(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(CONTENTS);
	}

	public static GrainSnapshot read(ItemStack stack) {
		var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		if (!data.contains(CONTENTS)) {
			return EMPTY;
		}
		return load(data.copyTag().getCompound(CONTENTS), true);
	}

	public boolean empty() {
		return bins.isEmpty();
	}

	public GrainSnapshot withoutPaper() {
		for (int i = 0; i < bins.size(); i++) {
			if (!bins.get(i).paper()) continue;

			var material = new ArrayList<Bin>(bins.size() - 1);
			material.addAll(bins.subList(0, i));
			for (int j = i + 1; j < bins.size(); j++) {
				Bin bin = bins.get(j);
				if (!bin.paper()) {
					material.add(bin);
				}
			}
			return material.isEmpty() ? EMPTY : new GrainSnapshot(material);
		}
		return this;
	}

	public boolean valid(boolean vessel) {
		if (bins.size() > (vessel ? 128 : MAX_BINS)) return false;

		int maxAmount = vessel ? CAPACITY : MAX_TOTAL;
		int maxPaper = vessel ? PAPER_LIMIT : 4096;
		int total = 0, paper = 0;
		for (Bin bin : bins) {
			if (bin.amount <= 0 || bin.amount > CAPACITY) return false;
			if (bin.remaining < 0 || bin.remaining > (vessel ? 0 : RegionLedger.LIFETIME)) return false;
			if (vessel && (bin.cell < 0 || bin.cell >= 4)) return false;

			total += bin.amount;
			if (total > maxAmount) return false;

			if (bin.paper()) {
				paper += bin.amount;
				if (paper > maxPaper) return false;
				continue;
			}
			if (!GrainTool.isPowder(bin.state) || bin.state != bin.state.getBlock().defaultBlockState()) return false;
			if (!vessel && (bin.cell >>> 26) > (GrainTool.isSnow(bin.state) ? 4 : 0)) return false;
		}
		return true;
	}

	public long fingerprint() {
		long hash = 1;
		for (var bin : bins) {
			hash = 31 * hash + bin.cell;
			hash = 31 * hash + Block.getId(bin.state);
			hash = 31 * hash + bin.amount;
		}
		return hash;
	}

	public int total() {
		int total = 0;
		for (var bin : bins) {
			total += bin.amount;
		}
		return total;
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		var palette = new LinkedHashMap<BlockState, Integer>();
		int[] values = new int[bins.size() * 3];
		int cursor = 0;
		for (var bin : bins) {
			values[cursor++] = bin.cell;
			values[cursor++] = palette.computeIfAbsent(bin.state, ignored -> palette.size());
			values[cursor++] = bin.packedAmount();
		}
		ListTag names = new ListTag();
		for (var state : palette.keySet()) {
			String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
			names.add(StringTag.valueOf(name));
		}
		tag.put("Palette", names);
		tag.putIntArray("Bins", values);
		return tag;
	}

	public void write(ItemStack stack) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			if (empty()) {
				tag.remove(CONTENTS);
			} else {
				tag.put(CONTENTS, save());
			}
		});
	}

	public record Bin(int cell, BlockState state, int amount, int remaining) {
		public Bin(int cell, BlockState state, int amount) {
			this(cell, state, amount, 0);
		}

		static Bin unpack(int cell, BlockState state, int packed) {
			return new Bin(cell, state, packed & 8191, packed >>> 13);
		}

		// 容器内的物料只占低 13 位，地面颗粒还要记录剩余寿命（游戏刻）。
		int packedAmount() {
			return amount | remaining << 13;
		}

		public boolean paper() {
			return state.is(Blocks.AIR);
		}
	}
}
