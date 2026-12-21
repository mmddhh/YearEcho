package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.tick.StackTicker;
import top.ctnstudio.yearecho.common.blockentity.firecracker.FirecrackerBlockEntity;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

public class FirecrackerScheduler {
	private static final Map<ServerLevel, LevelState> LEVELS = new HashMap<>();

	public static void queue(ServerLevel level, Runnable recheckAndConsume) {
		onServerThread(level, () -> state(level).callbacks.add(recheckAndConsume));
	}

	public static void watchPlaced(ServerLevel level, BlockPos pos, long deadline) {
		BlockPos position = pos.immutable();
		onServerThread(level, () -> state(level).placedDeadlines.schedule(position, deadline));
	}

	public static void containerChanged(ServerLevel level, BlockPos pos, @Nullable BlockEntity blockEntity) {
		if (FirecrackerContainerIndex.isSupported(blockEntity)) {
			state(level).containers.markDirty(pos);
		}
	}

	public static void chunkLoaded(ServerLevel level, ChunkPos chunk) {
		onServerThread(level, () -> state(level).containers.chunkLoaded(chunk));
	}

	public static void chunkUnloaded(ServerLevel level, ChunkPos chunk) {
		onServerThread(level, () -> removeChunk(level, chunk));
	}

	public static void itemJoined(ServerLevel level, ItemEntity item) {
		if (FuseStackUtil.fuse(item.getItem()) != null) {
			UUID id = item.getUUID();
			onServerThread(level, () -> state(level).drops.add(id));
		}
	}

	public static void itemTicked(ServerLevel level, ItemEntity item) {
		if (!item.isRemoved() && FuseStackUtil.fuse(item.getItem()) != null) {
			state(level).drops.add(item.getUUID());
		}
	}

	public static void levelUnloaded(ServerLevel level) {
		LEVELS.remove(level);
	}

	public static void serverStopped(MinecraftServer server) {
		LEVELS.keySet().removeIf(level -> level.getServer() == server);
	}

	public static void serverTick(MinecraftServer server) {
		Set<UUID> consumed = new HashSet<>();
		List<Runnable> bursts = new ArrayList<>();
		List<Runnable> callbacks = new ArrayList<>();

		for (ServerLevel level : server.getAllLevels()) {
			LevelState state = state(level);
			long now = FuseState.now(level);
			wakePlaced(level, state, now);
			callbacks.addAll(state.callbacks);
			state.callbacks.clear();

			for (ServerPlayer player : level.players()) {
				consumePlayer(level, player, now, consumed, bursts);
			}

			consumeDrops(level, state, now, consumed, bursts);
			state.containers.consumeDue(level, now, consumed, bursts);
		}

		bursts.forEach(Runnable::run);
		callbacks.forEach(Runnable::run);
	}

	private static void wakePlaced(ServerLevel level, LevelState state, long now) {
		if (!state.placedDeadlines.hasDue(now)) {
			return;
		}
		List<BlockPos> due = new ArrayList<>();
		state.placedDeadlines.drainDue(now, due);

		for (BlockPos pos : due) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
			if (chunk != null && chunk.getBlockEntities().get(pos) instanceof FirecrackerBlockEntity firecracker
					&& !firecracker.isRemoved()) {
				firecracker.wake(level);
			}
		}
	}

	static StackTicker fuseTicker(long now, Set<UUID> consumed, BiConsumer<ItemStack, FuseState> trigger) {
		return (stack, replace) -> FuseStackUtil.consume(stack, FuseStackUtil.fuse(stack), now, consumed,
				replace, fuse -> trigger.accept(stack, fuse));
	}

	private static void consumePlayer(
			ServerLevel level,
			ServerPlayer player,
			long now,
			Set<UUID> consumed,
			List<Runnable> bursts) {
		if (!player.isAlive()) {
			return;
		}

		Vec3 pos = player.position();
		Inventory inventory = player.getInventory();
		AbstractContainerMenu menu = player.containerMenu;
		boolean[] scrambled = {false};
		StackTicker ticker = fuseTicker(now, consumed, (stack, fuse) -> {
			if (SparklerItem.isLit(stack)) {
				bursts.add(() -> extinguishSparkler(level, pos));
				return;
			}
			ItemStack snapshot = stack.copy();
			bursts.add(() -> {
				FirecrackerContainerIndex.settleStack(level, pos, snapshot, fuse, null);
				if (!scrambled[0]) {
					FestivalProgress.trigger(player, "hand_blast_warning");
					scrambled[0] = true;
					FirecrackerContainerIndex.scrambleAndEjectPlayer(level, player, snapshot.getCount());
				}
			});
		});
		boolean changed = false;

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack held = inventory.getItem(slot);
			if (held.isEmpty() || !held.has(YearEchoDataComponents.FUSE.get())) {
				continue;
			}
			InteractionHand hand = slot == inventory.selected ? InteractionHand.MAIN_HAND
					: slot == Inventory.SLOT_OFFHAND ? InteractionHand.OFF_HAND : null;
			if (hand != null && !player.isSpectator()) {
				Vec3 handPosition = FuseExposure.handPoint(player, hand);
				changed |= FuseExposure.tickStack(level, held, handPosition, new AABB(handPosition, handPosition));
			} else {
				changed |= FuseExposure.clearEnvironmentExposure(held);
			}
			changed |= ticker.tickSlot(inventory, slot);
		}

		ItemStack carried = menu.getCarried();
		if (!carried.isEmpty() && carried.has(YearEchoDataComponents.FUSE.get())) {
			changed |= FuseExposure.clearEnvironmentExposure(carried);
			changed |= ticker.tickCarried(menu);
		}

		if (changed) {
			inventory.setChanged();
			menu.broadcastChanges();
		}
	}

	private static void consumeDrops(
			ServerLevel level,
			LevelState state,
			long now,
			Set<UUID> consumed,
			List<Runnable> bursts) {
		for (UUID id : List.copyOf(state.drops)) {
			if (!(level.getEntity(id) instanceof ItemEntity item) || item.isRemoved()) {
				state.drops.remove(id);
				continue;
			}
			ItemStack stack = item.getItem();
			if (FuseStackUtil.fuse(stack) == null) {
				state.drops.remove(id);
				continue;
			}

			Vec3 pos = item.position();
			ItemStack exposed = FuseExposure.exposedCopy(level, stack, pos, item.getBoundingBox());
			if (exposed != null) {
				item.setItem(exposed);
				if (FuseStackUtil.fuse(exposed) == null) {
					state.drops.remove(id);
					continue;
				}
			}
			StackTicker ticker = fuseTicker(now, consumed, (triggered, expired) -> {
				ItemStack snapshot = triggered.copy();
				bursts.add(SparklerItem.isLit(snapshot)
						? () -> extinguishSparkler(level, pos)
						: () -> FirecrackerContainerIndex.settleStack(level, pos, snapshot, expired, null));
			});
			if (ticker.tickDrop(item)) {
				state.drops.remove(id);
			}
		}
	}

	private static void extinguishSparkler(ServerLevel level, Vec3 pos) {
		level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.35F, 1.8F);
	}

	static boolean inChunk(BlockPos pos, ChunkPos chunk) {
		return (pos.getX() >> 4) == chunk.x && (pos.getZ() >> 4) == chunk.z;
	}

	private static void removeChunk(ServerLevel level, ChunkPos chunk) {
		LevelState state = LEVELS.get(level);
		if (state != null) {
			state.containers.chunkUnloaded(chunk);
			state.placedDeadlines.unload(chunk.x, chunk.z);
		}
	}

	private static void onServerThread(ServerLevel level, Runnable action) {
		if (level.getServer().isSameThread()) {
			action.run();
		} else {
			level.getServer().execute(action);
		}
	}

	private static LevelState state(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, ignored -> new LevelState());
	}

	private static class LevelState {
		private final FirecrackerContainerIndex containers = new FirecrackerContainerIndex();
		private final FuseDeadlines placedDeadlines = new FuseDeadlines();
		private final Set<UUID> drops = new HashSet<>();
		private final List<Runnable> callbacks = new ArrayList<>();
	}
}
