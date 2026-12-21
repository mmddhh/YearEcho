package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.blockentity.firecracker.FuseWireBlockEntity;
import top.ctnstudio.yearecho.common.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.common.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * 在服务端线程追踪引燃归属。同一装置只计一次，多发礼花筒和整挂鞭炮也一样。
 */
public final class PyroProgress extends SavedData {
	public static final String DATA_KEY = YearEcho.MOD_ID + "_pyro_progress";

	private static final Factory<PyroProgress> FACTORY = new Factory<>(PyroProgress::new,
			(tag, registries) -> restore(tag));
	private static final Set<String> DEFERRED_EVENTS = Set.of("burst", "string_and_bamboo", "fuse_chain", "chain_25_bursts",
			"long_fuse_32", "chain_container_blast", "five_in_one_tick", "triple_two_stage", "hopper_or_gui_chest_prank");
	private final Map<UUID, Set<String>> unclaimed = new HashMap<>();
	private final Map<BlockPos, Ignition> wires = new HashMap<>();
	private final Map<UUID, Ignition> devices = new HashMap<>();

	private final Map<UUID, Counts> players = new HashMap<>();
	private final Map<Explosion, Ignition> blasts = new WeakHashMap<>();
	private long nextCleanup;
	private Ignition parent;

	public static PyroProgress get(DimensionDataStorage storage) {
		return storage.computeIfAbsent(FACTORY, DATA_KEY);
	}

	private static PyroProgress state(ServerLevel level) {
		PyroProgress state = get(level.getDataStorage());
		long now = level.getGameTime();
		if (now >= state.nextCleanup) {
			state.nextCleanup = now + 200;
			boolean changed = state.devices.values().removeIf(entry -> now - entry.started > 2400);
			changed |= state.wires.keySet().removeIf(pos -> level.hasChunkAt(pos)
					&& (!(level.getBlockEntity(pos) instanceof FuseWireBlockEntity wire) || !wire.isBurning()));
			changed |= state.players.values().removeIf(entry -> now - entry.tick > 60);
			if (changed) {
				state.setDirty();
			}
		}
		return state;
	}

	private static PyroProgress edit(ServerLevel level) {
		PyroProgress state = state(level);
		state.setDirty();
		return state;
	}

	public static void claim(ServerPlayer player) {
		for (ServerLevel level : player.level().getServer().getAllLevels()) {
			PyroProgress state = get(level.getDataStorage());
			Set<String> events = state.unclaimed.get(player.getUUID());
			if (events == null) {
				continue;
			}
			if (events.contains("burst")) {
				FestivalProgress.burst(player);
			}
			for (String event : events) {
				if (!event.equals("burst")) {
					FestivalProgress.trigger(player, event);
				}
			}
			state.unclaimed.remove(player.getUUID());
			state.setDirty();
		}
	}

	private static ServerPlayer player(ServerLevel level, UUID owner) {
		return owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
	}

	public static void award(ServerLevel level, UUID owner, String id) {
		ServerPlayer player = player(level, owner);
		if (player != null) {
			FestivalProgress.trigger(player, id);
		} else if (owner != null && DEFERRED_EVENTS.contains(id)) {
			get(level.getDataStorage()).defer(owner, id);
		}
	}

	public static void lit(ServerLevel level, UUID owner) {
		ServerPlayer player = player(level, owner);
		if (player != null) {
			FestivalProgress.ignited(player);
		}
	}

	// 这里只传递同步触发的点火来源。延后触发的目标各自保留点火记录。
	private static void propagate(ServerLevel level, @Nullable Ignition source, Runnable action) {
		PyroProgress state = state(level);
		Ignition previous = state.parent;
		state.parent = source;
		try {
			action.run();
		} finally {
			state.parent = previous;
		}
	}

	public static void startWire(ServerLevel level, BlockPos pos, UUID owner) {
		PyroProgress state = edit(level);
		Ignition parent = state.parent;
		int length = parent == null || parent.fromBlast ? 1 : parent.length + 1;
		state.wires.put(pos.immutable(), new Ignition(level, owner, parent, length));
	}

	public static void advanceWire(ServerLevel level, BlockPos pos, UUID owner, Runnable action) {
		PyroProgress state = state(level);
		Ignition wire = state.wires.get(pos);
		if (wire == null || !Objects.equals(wire.owner, owner)) {
			// 引线记录缺失或点燃者改变时，从当前引线重新计长，避免沿用其他人的连锁进度。
			wire = new Ignition(level, owner, null, 1);
			state.wires.put(pos.immutable(), wire);
			state.setDirty();
		}
		propagate(level, wire, action);
	}

	public static void stopWire(ServerLevel level, BlockPos pos) {
		PyroProgress state = get(level.getDataStorage());
		if (state.wires.remove(pos) != null) {
			state.setDirty();
		}
	}

	private static Ignition ignite(ServerLevel level, UUID owner) {
		Ignition parent = state(level).parent;
		int length = parent == null || parent.fromBlast ? 0 : parent.length;
		Ignition device = new Ignition(level, owner, parent, length);
		device.fromBlast = parent != null && parent.fromBlast;
		if (length > 0 && ++device.chain.activations == 3) {
			award(level, owner, "fuse_chain");
		}
		lit(level, owner);
		return device;
	}

	public static void entityLit(Entity entity, UUID owner) {
		if (!(entity.level() instanceof ServerLevel level) || !entity.isAddedToLevel() || owner == null) {
			return;
		}
		trackEntity(level, entity, ignite(level, owner));
	}

	public static void transferred(ServerLevel level, Entity entity, FuseState fuse) {
		Ignition device = edit(level).devices.remove(fuse.id());
		if (device == null) {
			device = new Ignition(level, fuse.owner(), null, 0);
		}
		trackEntity(level, entity, device);
	}

	private static void trackEntity(ServerLevel level, Entity entity, Ignition device) {
		if (entity instanceof FireworkCarrierEntity carrier && !(entity instanceof TwoStageFirecrackerEntity)) {
			device.cracker = false;
			device.site = new LaunchSite(level, carrier, player(level, device.owner));
		}
		edit(level).devices.put(entity.getUUID(), device);
	}

	public static void fuseLit(ServerLevel level, FuseState fuse) {
		if (fuse == null || fuse.owner() == null) {
			return;
		}
		PyroProgress state = state(level);
		if (state.devices.containsKey(fuse.id())) {
			return;
		}
		state.devices.put(fuse.id(), ignite(level, fuse.owner()));
		state.setDirty();
	}

	public static void lateThrow(ServerLevel level, ItemStack stack, ThrownFirecracker thrown, UUID thrower) {
		FuseState fuse = FuseStackUtil.explosiveFuse(stack);
		if (fuse == null) {
			return;
		}
		int remaining = fuse.remaining(FuseState.now(level));
		if (remaining <= 0 || remaining >= 5) {
			return;
		}
		Ignition device = edit(level).devices.computeIfAbsent(fuse.id(), key -> new Ignition(level, fuse.owner(), null, 0));
		device.thrower = thrower;
		device.projectile = thrown.getUUID();
	}

	public static void containerRoute(ServerLevel level, ItemStack stack) {
		FuseState fuse = FuseStackUtil.explosiveFuse(stack);
		if (fuse == null || fuse.owner() == null || !stack.is(YearEchoItemTags.FIRECRACKERS)) {
			return;
		}
		Ignition device = edit(level).devices.computeIfAbsent(fuse.id(), key -> new Ignition(level, fuse.owner(), null, 0));
		device.routed = true;
	}

	public static void settle(ServerLevel level, FuseState fuse, boolean cracker, @Nullable BlockPos container, Runnable action) {
		Ignition device = edit(level).devices.remove(fuse.id());
		if (device == null) {
			device = new Ignition(level, fuse.owner(), null, 0);
		}
		device.cracker = cracker;
		device.thrower = null;
		propagate(level, device, action);
		if (container == null || !device.counted) {
			return;
		}
		if (device.routed) {
			award(level, device.owner, "hopper_or_gui_chest_prank");
		}
		if (device.fromBlast && device.chain.containers.size() < 3
				&& device.chain.containers.add(container.immutable()) && device.chain.containers.size() == 3) {
			award(level, device.owner, "chain_container_blast");
		}
	}

	public static void stringPop(ServerLevel level, Entity entity, UUID owner) {
		count(level, device(level, entity, owner), false);
	}

	private static Ignition device(ServerLevel level, @Nullable Entity source, UUID owner) {
		PyroProgress state = state(level);
		Ignition device = source == null ? state.parent : state.devices.get(source.getUUID());
		if (source instanceof ThrownFirecracker thrown) {
			FuseState fuse = FuseStackUtil.explosiveFuse(thrown.getItem());
			if (fuse != null) {
				device = state.devices.getOrDefault(fuse.id(), device);
			}
			if (device != null && !thrown.getUUID().equals(device.projectile)) {
				device.thrower = null;
			}
		}
		return device != null ? device : new Ignition(level, owner, null, 0);
	}

	public static void exploded(ServerLevel level, Explosion explosion, Entity source, UUID owner) {
		Ignition device = device(level, source, owner);
		state(level).blasts.put(explosion, device);
		boolean aerial = source instanceof TwoStageFirecrackerEntity stage && stage.getFlightTicks() > 0 && !stage.onGround();
		if (source instanceof TwoStageFirecrackerEntity stage) {
			stage.awardSlimePlacement(level);
		}
		count(level, device, aerial);
	}

	public static void tntJoined(ServerLevel level, PrimedTnt tnt) {
		Ignition wire = state(level).parent;
		if (wire != null && wire.length > 0) {
			edit(level).devices.put(tnt.getUUID(), wire);
		}
	}

	public static void chain(ServerLevel level, Explosion explosion, UUID launcher, Consumer<UUID> action) {
		PyroProgress state = state(level);
		Ignition source = state.blasts.get(explosion);
		if (explosion.getDirectSourceEntity() instanceof PrimedTnt tnt) {
			source = state.devices.remove(tnt.getUUID());
			if (source != null) {
				state.setDirty();
			}
			if (source != null && source.length >= 32) {
				award(level, source.owner, "long_fuse_32");
			}
		}
		UUID owner = source == null ? launcher : source.owner;
		Ignition wave = new Ignition(level, owner, source, 0);
		wave.fromBlast = true;
		propagate(level, wave, () -> action.accept(owner));
	}

	public static void harmed(ServerLevel level, Explosion blast, LivingEntity victim) {
		Ignition device = state(level).blasts.get(blast);
		if (device == null) {
			return;
		}
		if (victim.getUUID().equals(device.thrower)) {
			device.thrower = null;
		}
		if (device.cracker && (victim instanceof Villager || victim instanceof Animal)) {
			award(level, device.owner, "no_harm_villager_pet");
		}
	}

	public static void afterDamage(ServerLevel level, Explosion blast) {
		Ignition device = state(level).blasts.remove(blast);
		if (device != null && device.thrower != null) {
			award(level, device.thrower, "last_moment_throw");
		}
	}

	private static void count(ServerLevel level, Ignition device, boolean aerial) {
		if (device.counted) {
			return;
		}
		device.counted = true;
		PyroProgress state = edit(level);
		if (device.owner == null) {
			return;
		}
		ServerPlayer owner = player(level, device.owner);
		if (owner == null) {
			state.defer(device.owner, "burst");
		} else {
			FestivalProgress.burst(owner);
		}
		if (device.cracker) {
			award(level, device.owner, "string_and_bamboo");
		}
		if (device.length >= 32) {
			award(level, device.owner, "long_fuse_32");
		}
		if (++device.chain.bursts == 25) {
			award(level, device.owner, "chain_25_bursts");
		}
		Counts counts = state.players.computeIfAbsent(device.owner, id -> new Counts());
		long now = level.getGameTime();
		if (counts.tick != now) {
			counts.tick = now;
			counts.simultaneous = 0;
		}
		if (++counts.simultaneous == 5) {
			award(level, device.owner, "five_in_one_tick");
		}
		if (aerial) {
			while (!counts.aerial.isEmpty() && now - counts.aerial.peekFirst() > 60) {
				counts.aerial.removeFirst();
			}
			counts.aerial.addLast(now);
			if (counts.aerial.size() == 3) {
				award(level, device.owner, "triple_two_stage");
			}
		}
	}

	public static void heldShot(ServerLevel level, FireworkRocketEntity rocket, Entity owner) {
		Ignition device = new Ignition(level, owner.getUUID(), null, 0);
		device.cracker = false;
		device.site = new LaunchSite(level, rocket.position());
		edit(level).devices.put(rocket.getUUID(), device);
	}

	public static void launched(ServerLevel level, FireworkRocketEntity rocket, FireworkCarrierEntity tube, boolean last) {
		Ignition device = edit(level).devices.get(tube.getUUID());
		if (device == null) {
			return;
		}
		device.pending++;
		device.lastLaunched = last;
		edit(level).devices.put(rocket.getUUID(), device);
	}

	public static void blastDamage(ServerLevel level, ServerPlayer player) {
		for (Ignition device : edit(level).devices.values()) {
			if (device.site != null && player.getUUID().equals(device.owner)) {
				device.site.safe = false;
			}
		}
	}

	public static void bloom(ServerLevel level, Entity rocket, UUID owner) {
		Ignition device = edit(level).devices.remove(rocket.getUUID());
		if (device == null) {
			device = new Ignition(level, owner, null, 0);
			device.cracker = false;
		}
		count(level, device, false);
		ServerPlayer player = player(level, device.owner);
		if (player == null || device.site == null) {
			return;
		}
		if (device.pending > 0) {
			device.pending--;
		}
		boolean finished = device.pending == 0 && (device.lastLaunched || !(rocket instanceof FireworkRocketEntity));
		device.site.bloom(level, player, rocket, finished);
	}

	private static CompoundTag link(ListTag links, Map<Ignition, Integer> entries, Ignition ignition) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("Id", entries.computeIfAbsent(ignition, ignored -> entries.size()));
		links.add(tag);
		return tag;
	}

	private static void putId(CompoundTag tag, String key, @Nullable UUID id) {
		if (id != null) {
			tag.putString(key, id.toString());
		}
	}

	private static @Nullable UUID id(CompoundTag tag, String key) {
		if (!tag.contains(key)) {
			return null;
		}
		try {
			return UUID.fromString(tag.getString(key));
		} catch (IllegalArgumentException malformed) {
			return null;
		}
	}

	private static PyroProgress restore(CompoundTag root) {
		PyroProgress progress = new PyroProgress();
		Map<Integer, Chain> chains = new HashMap<>();
		for (Tag element : root.getList("Chains", Tag.TAG_COMPOUND)) {
			CompoundTag tag = (CompoundTag) element;
			Chain chain = new Chain();
			chain.activations = tag.getInt("Activations");
			chain.bursts = tag.getInt("Bursts");
			for (long pos : tag.getLongArray("Containers")) {
				chain.containers.add(BlockPos.of(pos));
			}
			chains.put(tag.getInt("Id"), chain);
		}
		Map<Integer, Ignition> entries = new HashMap<>();
		for (Tag element : root.getList("Ignitions", Tag.TAG_COMPOUND)) {
			CompoundTag tag = (CompoundTag) element;
			Chain chain = chains.get(tag.getInt("Chain"));
			if (chain == null) {
				continue;
			}
			Ignition ignition = new Ignition(tag.getLong("Started"), id(tag, "Owner"), chain, tag.getInt("Length"));
			ignition.counted = tag.getBoolean("Counted");
			ignition.fromBlast = tag.getBoolean("Blast");
			ignition.routed = tag.getBoolean("Routed");
			ignition.cracker = tag.getBoolean("Cracker");
			ignition.thrower = id(tag, "Thrower");
			ignition.projectile = id(tag, "Projectile");
			ignition.pending = tag.getInt("Pending");
			ignition.lastLaunched = tag.getBoolean("Last");
			if (tag.contains("Site")) {
				ignition.site = new LaunchSite(tag.getCompound("Site"));
			}
			entries.put(tag.getInt("Id"), ignition);
		}
		for (Tag element : root.getList("Links", Tag.TAG_COMPOUND)) {
			CompoundTag tag = (CompoundTag) element;
			Ignition entry = entries.get(tag.getInt("Id"));
			if (entry == null) {
				continue;
			}
			UUID device = id(tag, "Device");
			if (device != null) {
				progress.devices.put(device, entry);
			}
			if (tag.contains("Wire")) {
				progress.wires.put(BlockPos.of(tag.getLong("Wire")), entry);
			}
		}
		for (Tag element : root.getList("Counters", Tag.TAG_COMPOUND)) {
			CompoundTag tag = (CompoundTag) element;
			UUID player = id(tag, "Player");
			if (player == null) {
				continue;
			}
			Counts counts = new Counts();
			counts.tick = tag.getLong("Tick");
			counts.simultaneous = tag.getInt("Simultaneous");
			for (long tick : tag.getLongArray("Aerial")) {
				counts.aerial.addLast(tick);
			}
			progress.players.put(player, counts);
		}
		for (Tag element : root.getList("Deferred", Tag.TAG_COMPOUND)) {
			CompoundTag tag = (CompoundTag) element;
			UUID player = id(tag, "Player");
			if (player == null) {
				continue;
			}
			for (String key : DEFERRED_EVENTS) {
				if (tag.getBoolean(key)) {
					progress.defer(player, key);
				}
			}
		}
		return progress;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		return tag.merge(snapshot());
	}

	private void defer(UUID owner, String event) {
		if (unclaimed.computeIfAbsent(owner, ignored -> new HashSet<>()).add(event)) {
			setDirty();
		}
	}

	// 存档保留对象之间的共享关系。一轮连发可同时对应多个在飞火箭的 UUID，
	// 多个装置也可以共同推进同一条连锁进度。
	private CompoundTag snapshot() {
		CompoundTag root = new CompoundTag();
		Map<Chain, Integer> chains = new IdentityHashMap<>();
		Map<Ignition, Integer> entries = new IdentityHashMap<>();
		ListTag chainData = new ListTag();
		ListTag ignitions = new ListTag();
		ListTag links = new ListTag();
		devices.forEach((id, device) -> link(links, entries, device).putString("Device", id.toString()));
		wires.forEach((pos, wire) -> link(links, entries, wire).putLong("Wire", pos.asLong()));
		entries.forEach((entry, index) -> {
			CompoundTag tag = new CompoundTag();
			tag.putInt("Id", index);
			tag.putInt("Chain", chains.computeIfAbsent(entry.chain, ignored -> chains.size()));
			putId(tag, "Owner", entry.owner);
			putId(tag, "Thrower", entry.thrower);
			putId(tag, "Projectile", entry.projectile);
			tag.putLong("Started", entry.started);
			tag.putInt("Length", entry.length);
			tag.putBoolean("Counted", entry.counted);
			tag.putBoolean("Blast", entry.fromBlast);
			tag.putBoolean("Routed", entry.routed);
			tag.putBoolean("Cracker", entry.cracker);
			tag.putInt("Pending", entry.pending);
			tag.putBoolean("Last", entry.lastLaunched);
			if (entry.site != null) {
				tag.put("Site", entry.site.save());
			}
			ignitions.add(tag);
		});
		chains.forEach((chain, index) -> {
			CompoundTag tag = new CompoundTag();
			tag.putInt("Id", index);
			tag.putInt("Activations", chain.activations);
			tag.putInt("Bursts", chain.bursts);
			tag.putLongArray("Containers", chain.containers.stream().mapToLong(BlockPos::asLong).toArray());
			chainData.add(tag);
		});
		ListTag counters = new ListTag();
		players.forEach((id, counts) -> {
			CompoundTag tag = new CompoundTag();
			putId(tag, "Player", id);
			tag.putLong("Tick", counts.tick);
			tag.putInt("Simultaneous", counts.simultaneous);
			tag.putLongArray("Aerial", counts.aerial.stream().mapToLong(Long::longValue).toArray());
			counters.add(tag);
		});
		ListTag deferred = new ListTag();
		unclaimed.forEach((id, rewards) -> {
			CompoundTag tag = new CompoundTag();
			putId(tag, "Player", id);
			for (String reward : rewards) {
				tag.putBoolean(reward, true);
			}
			deferred.add(tag);
		});
		root.put("Chains", chainData);
		root.put("Ignitions", ignitions);
		root.put("Links", links);
		root.put("Counters", counters);
		root.put("Deferred", deferred);
		return root;
	}

	private static final class Chain {
		final Set<BlockPos> containers = new HashSet<>();
		int activations;
		int bursts;
	}

	private static final class Ignition {
		final UUID owner;
		final Chain chain;
		final int length;
		final long started;
		boolean counted;
		boolean fromBlast;
		boolean routed;
		boolean cracker = true;
		UUID thrower;
		UUID projectile;
		int pending;
		boolean lastLaunched;
		LaunchSite site;

		private Ignition(ServerLevel level, UUID owner, Ignition previous, int length) {
			this(level.getGameTime(), owner, previous != null && owner != null && owner.equals(previous.owner)
					? previous.chain : new Chain(), length);
		}

		private Ignition(long started, UUID owner, Chain chain, int length) {
			this.owner = owner;
			this.started = started;
			this.length = length;
			this.chain = chain;
		}
	}

	private static final class Counts {
		final ArrayDeque<Long> aerial = new ArrayDeque<>();
		long tick = -1;
		int simultaneous;
	}
}
