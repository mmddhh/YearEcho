package top.ctnstudio.yearecho.common.gameplay.granular;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.UUID;

/**
 * 按维度保存有容量上限的存档，供后来进入视野的玩家使用。只写入发生变化的统计表。
 */
public class RegionLedger extends SavedData {
	public static final int LIMIT = 512;
	public static final long LIFETIME = 60 * 20;
	private static final Factory<RegionLedger> FACTORY = new Factory<>(RegionLedger::new, RegionLedger::read);
	private final LinkedHashMap<Long, Entry> chunks = new LinkedHashMap<>();
	private UUID namespace = UUID.randomUUID();
	private long serial;

	public RegionLedger() {
		setDirty();
	}

	public static RegionLedger get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, "yearecho_grains");
	}

	public static RegionLedger read(CompoundTag tag, HolderLookup.Provider registries) {
		RegionLedger ledger = new RegionLedger();
		if (tag.hasUUID("World")) {
			ledger.namespace = tag.getUUID("World");
		}
		ledger.serial = tag.getLong("Serial");
		for (Tag raw : tag.getList("Regions", Tag.TAG_COMPOUND)) {
			CompoundTag item = (CompoundTag) raw;
			var snapshot = GrainSnapshot.load(item, false).withoutPaper();
			if (snapshot.empty()) {
				continue;
			}
			ledger.chunks.put(item.getLong("Chunk"), new Entry(item.getLong("Version"), item.getLong("Tick"), snapshot));
			if (ledger.chunks.size() == LIMIT) {
				break;
			}
		}
		return ledger;
	}

	public UUID namespace() {
		return namespace;
	}

	public void clear(int mask) {
		// 丢弃仍使用上一代数据的客户端迟交的更新。
		namespace = UUID.randomUUID();
		var iterator = chunks.entrySet().iterator();
		while (iterator.hasNext()) {
			var pair = iterator.next();
			var previous = pair.getValue();
			var keep = previous.snapshot.bins().stream().filter(bin -> !GrainClear.matches(mask, bin.state())).toList();
			if (keep.isEmpty()) {
				iterator.remove();
			} else {
				if (keep.size() != previous.snapshot.bins().size()) {
					pair.setValue(new Entry(++serial, previous.tick, new GrainSnapshot(keep)));
				}
			}
		}
		setDirty();
	}

	public Entry find(long key, long now) {
		Entry entry = chunks.get(key);
		if (entry != null && now - entry.tick > LIFETIME) {
			chunks.remove(key);
			setDirty();
			return null;
		}
		return entry;
	}

	public Entry update(long key, long now, long expected, GrainSnapshot snapshot) {
		Entry old = find(key, now);
		if ((old == null ? 0 : old.version) != expected) {
			return old;
		}
		snapshot = snapshot.withoutPaper();
		if (snapshot.empty()) {
			if (old != null) {
				chunks.remove(key);
				setDirty();
			}
			return null;
		}
		if (old != null && old.snapshot.equals(snapshot)) {
			return old;
		}
		Entry entry = new Entry(++serial, now, snapshot);
		chunks.remove(key);
		chunks.put(key, entry);
		while (chunks.size() > LIMIT) {
			chunks.pollFirstEntry();
		}
		setDirty();
		return entry;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		tag.putUUID("World", namespace);
		tag.putLong("Serial", serial);
		ListTag list = new ListTag();
		chunks.forEach((key, entry) -> {
			CompoundTag item = entry.snapshot.save();
			item.putLong("Chunk", key);
			item.putLong("Version", entry.version);
			item.putLong("Tick", entry.tick);
			list.add(item);
		});
		tag.put("Regions", list);
		return tag;
	}

	public record Entry(long version, long tick, GrainSnapshot snapshot) {
	}
}
