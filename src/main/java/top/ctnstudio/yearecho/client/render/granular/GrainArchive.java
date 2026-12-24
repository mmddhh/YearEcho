package top.ctnstudio.yearecho.client.render.granular;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.network.PacketDistributor;
import top.ctnstudio.yearecho.client.effect.firecracker.PaperDebris;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSync;
import top.ctnstudio.yearecho.world.item.granular.GrainTool;
import top.ctnstudio.yearecho.common.gameplay.granular.RegionLedger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 以上次确认的区块和容器状态为基准，核对本地观测到的颗粒。
 */
class GrainArchive {
	private static final List<ChunkPos> REQUEST_ORDER = requestOrder();

	private final ClientLevel level;
	private final GrainWorld world;
	// 记录只属于当前 ClientLevel。玩家进入世界时，初始状态由服务端提供。
	private final LinkedHashMap<Long, RegionLedger.Entry> recent = new LinkedHashMap<>();
	private final Map<Long, GrainSync> replies = new HashMap<>();
	private final Map<Long, Long> requested = new HashMap<>();
	private final Map<Long, Long> revisions = new HashMap<>();
	private final Map<Long, RegionLedger.Entry> writing = new HashMap<>();
	private final Set<Long> resident = new HashSet<>();
	private final Set<Long> populated = new HashSet<>();
	private final Set<Long> clearing = new HashSet<>();
	private final LinkedHashMap<Integer, Long> vessels = new LinkedHashMap<>(64, .75f, true);
	private final Map<Integer, Long> lastReport = new HashMap<>();
	private final Map<Long, Long> lastPush = new HashMap<>();
	private UUID namespace = GrainSync.UNASSIGNED;
	private long lastTick = Long.MIN_VALUE;

	GrainArchive(ClientLevel level, GrainWorld world) {
		this.level = level;
		this.world = world;
	}

	void cleared(UUID next) {
		recent.clear();
		namespace = next;
		replies.clear();
		requested.clear();
		revisions.clear();
		writing.clear();
		lastPush.clear();
		clearing.clear();
		// 驻留区块仍保有其他材料，恢复时跳过它们以免重复生成。
	}

	void receive(GrainSync message) {
		if (!message.dimension().equals(level.dimension().location()) || !message.snapshot().valid(false)) {
			return;
		}
		if (!ready()) {
			namespace = message.namespace();
		}
		if (!namespace.equals(message.namespace())) {
			return;
		}
		long key = message.key();
		var pending = writing.remove(key);
		requested.remove(key);
		if (message.kind() == GrainSync.ACK) {
			if (pending == null) {
				return;
			}
			revisions.put(key, message.version());
			remember(key, new RegionLedger.Entry(message.version(), message.tick(), pending.snapshot()));
			if (pending.snapshot().empty()) {
				clearing.remove(key);
			}
		} else {
			replies.put(key, message);
		}
	}

	boolean ready() {
		return !GrainSync.UNASSIGNED.equals(namespace);
	}

	private void remember(long key, RegionLedger.Entry entry) {
		recent.remove(key);
		if (entry.snapshot().empty()) {
			return;
		}
		recent.put(key, entry);
		if (recent.size() > RegionLedger.LIMIT) {
			recent.pollFirstEntry();
		}
	}

	private void send(int kind, long key, long version, long tick, GrainSnapshot snapshot) {
		PacketDistributor.sendToServer(new GrainSync(kind, level.dimension().location(), namespace, key, version, tick, snapshot));
	}

	void tick() {
		long now = level.getGameTime();
		if (lastTick == now) return;

		lastTick = now;
		var player = Minecraft.getInstance().player;
		if (player == null || player.level() != level) return;

		ChunkPos center = player.chunkPosition();
		applyReplies(now);
		requested.values().removeIf(time -> now - time > 80);
		writing.values().removeIf(entry -> now - entry.tick() > 80);
		revisions.keySet().removeIf(key -> !resident.contains(key)
				&& (Math.abs(center.x - ChunkPos.getX(key)) > 3 || Math.abs(center.z - ChunkPos.getZ(key)) > 3));
		requestNext(center, now);
	}

	private void applyReplies(long now) {
		for (var message : replies.values()) {
			long key = message.key();
			var entry = new RegionLedger.Entry(message.version(), message.tick(), message.snapshot().withoutPaper());
			var local = recent.get(key);
			if (local != null && local.version() == entry.version() && local.tick() >= entry.tick()
					&& now - local.tick() <= RegionLedger.LIFETIME) {
				entry = local;
			}
			boolean missing = !resident.contains(key) && !clearing.contains(key);
			if (missing && !entry.snapshot().empty() && level.hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key))) {
				restore(key, entry, now);
				resident.add(key);
				populated.add(key);
			}
			if (!entry.snapshot().empty() || local != null) {
				remember(key, entry);
			}
			revisions.put(key, message.version());
		}
		replies.clear();
	}

	private void requestNext(ChunkPos center, long now) {
		for (ChunkPos offset : REQUEST_ORDER) {
			int x = center.x + offset.x;
			int z = center.z + offset.z;
			long key = ChunkPos.asLong(x, z);
			if (revisions.containsKey(key) || requested.containsKey(key) || !level.hasChunk(x, z)) continue;

			requested.put(key, now);
			send(GrainSync.REQUEST, key, 0, 0, GrainSnapshot.EMPTY);
			return;
		}
	}

	private static List<ChunkPos> requestOrder() {
		var offsets = new ArrayList<ChunkPos>();
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				offsets.add(new ChunkPos(x, z));
			}
		}
		// 稳定排序保持同一圈内先 x 后 z 的请求顺序。
		offsets.sort(Comparator.comparingInt(p -> Math.max(Math.abs(p.x), Math.abs(p.z))));
		return List.copyOf(offsets);
	}

	private void restore(long key, RegionLedger.Entry entry, long now) {
		var chunk = new ChunkPos(key);
		for (var bin : entry.snapshot().bins()) {
			int cell = bin.cell();
			Vec3 at = new Vec3(chunk.getMinBlockX() + (cell & 63) * .25 + .125,
					((cell >>> 12) & 16383) * .25 - 2048 + .125, chunk.getMinBlockZ() + (cell >> 6 & 63) * .25 + .125);
			var pos = BlockPos.containing(at);
			if (level.isOutsideBuildHeight(pos) || level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)) {
				continue;
			}
			long expires = entry.tick() + bin.remaining();
			if (expires <= now) {
				continue;
			}
			int face = cell >>> 26;
			if (face >= 1 && face <= 4 && GrainTool.isSnow(bin.state())) {
				Vec3 normal = switch (face) {
					case 1 -> new Vec3(1, 0, 0);
					case 2 -> new Vec3(-1, 0, 0);
					case 3 -> new Vec3(0, 0, 1);
					default -> new Vec3(0, 0, -1);
				};
				var hit = level.clip(new ClipContext(at.add(normal.scale(.15)), at.subtract(normal.scale(.26)),
						ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
				if (hit.getType() == HitResult.Type.BLOCK && Vec3.atLowerCornerOf(hit.getDirection().getNormal()).equals(normal)) {
					world.snowPatch(hit.getLocation(), normal, bin.state(), bin.amount(), expires);
					continue;
				}
			}
			world.resume(at, bin.state(), bin.amount(), expires);
		}
	}

	void restoreTools(ToolScene scene) {
		long now = level.getGameTime();
		for (var vessel : scene.vessels.values()) {
			if (vessel.id() <= 0) {
				continue;
			}
			boolean known = vessels.put(vessel.id(), now) != null;
			if (vessels.size() > 4096) {
				vessels.pollFirstEntry();
			}
			if (known || vessel.cargo().empty()) {
				continue;
			}
			for (var bin : vessel.cargo().bins()) {
				var inside = vessel.inside();
				int left = bin.amount();
				while (left > 0) {
					int count = Math.min(16, left);
					var at = vessel.world(new Vec3((level.random.nextDouble() * 2 - 1) * (inside.x - .12),
							(bin.cell() - 1.5) * inside.y * .42, (level.random.nextDouble() * 2 - 1) * (inside.z - .12)));
					if (bin.paper()) {
						PaperDebris.restore(level, at, count, 1200);
					} else {
						world.resume(at, bin.state(), count);
					}
					left -= count;
				}
			}
			lastReport.put(vessel.id(), now + 5);
		}
	}

	static class Histogram {
		private final Long2IntOpenHashMap cells = new Long2IntOpenHashMap();
		private final Long2IntOpenHashMap lifetime = new Long2IntOpenHashMap();
		private int shift;

		void add(int cell, BlockState state, int weight, int ticks) {
			long key = (long) cell << 32 | (Block.getId(state) & 0xffffffffL);
			if (cells.size() == GrainSnapshot.MAX_BINS && shift < 2 && !cells.containsKey(coarse(key))) {
				// 密集区块先合并相邻格子以保留总数，再按需降低存储精度。
				shift++;
				var old = cells.clone();
				cells.clear();
				var ages = lifetime.clone();
				lifetime.clear();
				for (var entry : old.long2IntEntrySet()) {
					long target = coarse(entry.getLongKey());
					cells.addTo(target, entry.getIntValue());
					int left = ages.get(entry.getLongKey());
					if (left > 0) {
						lifetime.put(target, Math.min(left, lifetime.getOrDefault(target, left)));
					}
				}
			}
			long bucket = coarse(key);
			if (cells.size() >= GrainSnapshot.MAX_BINS && !cells.containsKey(bucket)) {
				return;
			}
			cells.addTo(bucket, weight);
			if (ticks > 0) {
				lifetime.put(bucket, Math.min(ticks, lifetime.getOrDefault(bucket, ticks)));
			}
		}

		private long coarse(long key) {
			if (shift == 0) {
				return key;
			}
			int step = 1 << shift;
			long axes = (1L | 1L << 6 | 1L << 12) << 32;
			return (key & ~(axes * (step - 1))) | axes * (step / 2);
		}

		GrainSnapshot snapshot() {
			var bins = new ArrayList<GrainSnapshot.Bin>(cells.size());
			for (var cell : cells.long2IntEntrySet()) {
				long key = cell.getLongKey();
				bins.add(new GrainSnapshot.Bin((int) (key >> 32), Block.stateById((int) key), Math.min(4096, cell.getIntValue()), lifetime.get(key)));
			}
			bins.sort(Comparator.comparingInt(GrainSnapshot.Bin::cell).thenComparingInt(b -> Block.getId(b.state())));
			return new GrainSnapshot(bins);
		}
	}

	class Capture {
		final long time = level.getGameTime();
		private final Long2ObjectOpenHashMap<Histogram> ground = new Long2ObjectOpenHashMap<>();
		private final Map<Integer, Histogram> cargo = new HashMap<>();
		private final LongOpenHashSet retained = new LongOpenHashSet();
		private final List<ToolScene.Vessel> nearby = new ArrayList<>();
		private final Long2ObjectOpenHashMap<List<ToolScene.Vessel>> vesselCells = new Long2ObjectOpenHashMap<>();
		private final Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
		private long lastChunk;
		private Histogram histogram;

		Capture() {
			for (var v : world.tools.vessels.values()) {
				if (v.center().distanceToSqr(eye) > 32 * 32) {
					continue;
				}
				nearby.add(v);
				Vec3 p = v.center();
				for (int x = Mth.floor(p.x - .6) >> 2; x <= Mth.floor(p.x + .6) >> 2; x++) {
					for (int z = Mth.floor(p.z - .6) >> 2; z <= Mth.floor(p.z + .6) >> 2; z++) {
						vesselCells.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> new ArrayList<>()).add(v);
					}
				}
			}
		}

		boolean sample(double x, double y, double z, BlockState state, int weight, int life, int face, boolean far) {
			var candidates = vesselCells.get(ChunkPos.asLong(Mth.floor(x) >> 2, Mth.floor(z) >> 2));
			if (candidates == null) {
				candidates = List.of();
			}
			for (var v : candidates) {
				if (v.center().distanceToSqr(x, y, z) > .6) {
					continue;
				}
				var point = new Vec3(x, y, z);
				if (!v.contains(point)) {
					continue;
				}
				int layer = Math.clamp((int) (2 + v.local(point).y * 2 / v.inside().y), 0, 3);
				cargo.computeIfAbsent(v.id(), id -> new Histogram()).add(layer, state, weight, 0);
				return true;
			}
			if (state.isAir()) {
				return false;
			}
			long key = ChunkPos.asLong(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
			if (histogram == null || lastChunk != key) {
				lastChunk = key;
				histogram = ground.computeIfAbsent(key, ignored -> new Histogram());
			}
			if (!far) {
				retained.add(key);
			}
			int cell = (Mth.floor(x * 4) & 63) | ((Mth.floor(z * 4) & 63) << 6) | ((Mth.floor(y * 4) + 8192 & 16383) << 12);
			histogram.add(cell | (face << 26), state, weight, life);
			return false;
		}

		void finish() {
			var player = Minecraft.getInstance().player;
			if (player == null) {
				return;
			}
			for (var v : nearby) {
				var current = world.tools.vessels.get(v.id());
				if (current == null || v.id() <= 0 || !current.cargo().equals(v.cargo()) || current.target() != v.target()
						|| lastReport.getOrDefault(v.id(), -100L) + 4 > time) {
					continue;
				}
				if (!GrainSync.owns(player, v.center())) {
					continue;
				}
				var entry = cargo.get(v.id());
				var value = entry == null ? GrainSnapshot.EMPTY : entry.snapshot();
				if (!value.equals(v.cargo()) && value.valid(true)) {
					send(GrainSync.BASIN, v.target(), v.id(), v.cargo().fingerprint(), value);
					lastReport.put(v.id(), time);
				}
			}
			if (!ready()) {
				return;
			}
			clearing.removeIf(key -> !revisions.containsKey(key) && !writing.containsKey(key));
			for (long key : populated) {
				if (!ground.containsKey(key)) {
					clearing.add(key);
				}
			}
			for (long key : clearing) {
				ground.computeIfAbsent(key, ignored -> new Histogram());
			}
			int allowed = 4;
			for (var pair : ground.long2ObjectEntrySet()) {
				long key = pair.getLongKey();
				var value = pair.getValue().snapshot();
				if (!value.valid(false)) {
					continue;
				}
				if (!value.empty()) {
					clearing.remove(key);
				}
				if (retained.contains(key)) {
					populated.add(key);
					resident.add(key);
				} else {
					populated.remove(key);
					resident.remove(key);
				}
				var old = recent.get(key);
				if (!retained.contains(key) && !value.empty()) {
					long version = revisions.getOrDefault(key, old == null ? 0L : old.version());
					remember(key, new RegionLedger.Entry(version, time, value));
					revisions.remove(key);
					continue;
				}
				if (old != null && old.snapshot().equals(value) && !writing.containsKey(key)) {
					clearing.remove(key);
					continue;
				}
				if (!revisions.containsKey(key) || writing.containsKey(key) || lastPush.getOrDefault(key, -40L) + 20 > time
						|| player.isSpectator() || allowed <= 0 || player.chunkPosition().getChessboardDistance(new ChunkPos(key)) > 4
						|| !GrainSync.writer(player, new ChunkPos(key))) {
					continue;
				}
				var update = new RegionLedger.Entry(revisions.get(key), time, value);
				writing.put(key, update);
				lastPush.put(key, time);
				send(GrainSync.UPDATE, key, update.version(), time, value);
				allowed--;
			}
			lastPush.values().removeIf(t -> time - t > 80);
			lastReport.values().removeIf(t -> time - t > 80);
		}
	}
}
