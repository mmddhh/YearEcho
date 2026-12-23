package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

class FuseDeadlines {
	private final NavigableMap<Long, Set<BlockPos>> byTick = new TreeMap<>();
	private final Map<Long, Map<BlockPos, Long>> byChunk = new HashMap<>();

	private static long chunkKey(int chunkX, int chunkZ) {
		return (long) chunkX << 32 | (chunkZ & 0xFFFFFFFFL);
	}

	private static long chunkOf(BlockPos pos) {
		return chunkKey(pos.getX() >> 4, pos.getZ() >> 4);
	}

	void schedule(BlockPos pos, long deadline) {
		BlockPos key = pos.immutable();
		Long previous = byChunk.computeIfAbsent(chunkOf(key), ignored -> new HashMap<>()).put(key, deadline);
		if (previous != null) {
			if (previous == deadline) {
				return;
			}
			removeFromTick(key, previous);
		}
		byTick.computeIfAbsent(deadline, ignored -> new LinkedHashSet<>()).add(key);
	}

	void cancel(BlockPos pos) {
		Long deadline = removeFromChunk(pos);
		if (deadline != null) {
			removeFromTick(pos, deadline);
		}
	}

	void unload(int chunkX, int chunkZ) {
		Map<BlockPos, Long> entries = byChunk.remove(chunkKey(chunkX, chunkZ));
		if (entries != null) {
			entries.forEach(this::removeFromTick);
		}
	}

	boolean hasDue(long now) {
		return !byTick.isEmpty() && byTick.firstKey() <= now;
	}

	void drainDue(long now, Collection<BlockPos> output) {
		while (hasDue(now)) {
			for (BlockPos pos : byTick.pollFirstEntry().getValue()) {
				removeFromChunk(pos);
				output.add(pos);
			}
		}
	}

	private @Nullable Long removeFromChunk(BlockPos pos) {
		long chunk = chunkOf(pos);
		Map<BlockPos, Long> entries = byChunk.get(chunk);
		if (entries == null) {
			return null;
		}
		Long deadline = entries.remove(pos);
		if (entries.isEmpty()) {
			byChunk.remove(chunk);
		}
		return deadline;
	}

	private void removeFromTick(BlockPos pos, long deadline) {
		Set<BlockPos> entries = byTick.get(deadline);
		entries.remove(pos);
		if (entries.isEmpty()) {
			byTick.remove(deadline);
		}
	}
}
