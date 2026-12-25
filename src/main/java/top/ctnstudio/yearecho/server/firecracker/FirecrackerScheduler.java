package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.tick.StackTicker;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.item.firework.LongFireworkTubeItem;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.util.server.firecracker.FuseInventory;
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
		// 所有维度共用本刻的引信去重集合，防止同一枚鞭炮在跨维度移交时结算两次。
		Set<UUID> consumed = new HashSet<>();
		List<Runnable> bursts = new ArrayList<>();
		List<Runnable> callbacks = new ArrayList<>();

		for (ServerLevel level : server.getAllLevels()) {
			LevelState state = state(level);
			long now = FuseState.now(level);
			if (!state.callbacks.isEmpty()) {
				callbacks.addAll(state.callbacks);
				state.callbacks.clear();
			}

			for (ServerPlayer player : level.players()) {
				consumePlayer(level, player, now, consumed, bursts);
			}
			consumeDrops(level, state, now, consumed, bursts);
			state.containers.consumeDue(level, now, consumed, bursts);
		}
		// 等背包、掉落物和容器都完成扣除后再引爆，避免连锁爆炸改动尚在遍历的槽位。
		bursts.forEach(Runnable::run);
		callbacks.forEach(Runnable::run);
	}

	static StackTicker fuseTicker(long now, Set<UUID> consumed, BiConsumer<ItemStack, FuseState> trigger) {
		return (stack, replace) -> FuseStackUtil.consume(stack, FuseStackUtil.fuse(stack), now, consumed,
				replace, fuse -> trigger.accept(stack, fuse));
	}

	private static void consumePlayer(ServerLevel level, ServerPlayer player, long now,
			Set<UUID> consumed, List<Runnable> bursts) {
		if (!player.isAlive()) {
			return;
		}

		Inventory inventory = player.getInventory();
		AbstractContainerMenu menu = player.containerMenu;
		StackTicker ticker = null;
		boolean changed = false;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack held = inventory.getItem(slot);
			if (held.isEmpty() || !FuseInventory.has(held)) {
				continue;
			}

			if (ticker == null) {
				ticker = playerTicker(level, player, now, consumed, bursts);
			}
			changed |= FuseInventory.tickExposure(level, player, slot, held);
			changed |= ticker.tickSlot(inventory, slot);
		}
		ItemStack carried = menu.getCarried();
		if (!carried.isEmpty() && FuseInventory.has(carried)) {
			if (ticker == null) {
				ticker = playerTicker(level, player, now, consumed, bursts);
			}
			changed |= FuseExposure.clearEnvironmentExposure(carried);
			changed |= ticker.tickCarried(menu);
		}
		if (changed) {
			inventory.setChanged();
			menu.broadcastChanges();
		}
	}

	private static StackTicker playerTicker(ServerLevel level, ServerPlayer player, long now,
			Set<UUID> consumed, List<Runnable> bursts) {
		Vec3 pos = player.position();
		boolean[] scrambled = {false};
		StackTicker otherFuses = fuseTicker(now, consumed, (stack, fuse) -> {
			if (SparklerItem.isLit(stack)) {
				bursts.add(() -> extinguishSparkler(level, pos));
				return;
			}
			ItemStack snapshot = stack.copy();
			bursts.add(() -> settlePlayerBlast(level, player, pos, snapshot, fuse, scrambled));
		});
		return (stack, replace) -> {
			if (FuseInventory.isChainSlot(player, stack) && (FirecrackerChainEntity.isPopping(stack)
					|| player.getMainHandItem() == stack || player.getOffhandItem() == stack)) {
				return FirecrackerChainEntity.tickHeld(level, player, stack, now);
			}
			if (stack.getItem() instanceof LongFireworkTubeItem tube) {
				return tube.tickSalvo(level, player, stack, now, consumed, bursts);
			}
			return otherFuses.tick(stack, replace);
		};
	}

	private static void settlePlayerBlast(ServerLevel level, ServerPlayer player, Vec3 pos, ItemStack snapshot,
			FuseState fuse, boolean[] scrambled) {
		FirecrackerContainerIndex.settleStack(level, pos, snapshot, fuse, null);
		if (!scrambled[0]) {
			FestivalProgress.trigger(player, "hand_blast_warning");
			scrambled[0] = true;
			FirecrackerContainerIndex.scrambleAndEjectPlayer(level, player, snapshot.getCount());
		}
	}

	private static void consumeDrops(
			ServerLevel level,
			LevelState state,
			long now,
			Set<UUID> consumed,
			List<Runnable> bursts) {
		if (state.drops.isEmpty()) {
			return;
		}

		for (UUID id : List.copyOf(state.drops)) {
			if (!(level.getEntity(id) instanceof ItemEntity item) || item.isRemoved()) {
				state.drops.remove(id);
				continue;
			}
			ItemStack stack = item.getItem();
			FuseState fuse = FuseStackUtil.fuse(stack);
			if (fuse == null) {
				state.drops.remove(id);
				continue;
			}
			Vec3 pos = item.position();
			ItemStack exposed = FuseExposure.exposedCopy(level, stack, pos, item.getBoundingBox());
			if (exposed != null) {
				item.setItem(exposed);
				fuse = FuseStackUtil.fuse(exposed);
				if (fuse == null) {
					state.drops.remove(id);
					continue;
				}
			}
			if (!fuse.isDue(now)) {
				continue;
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
		return (pos.getX() & ~15) == chunk.getMinBlockX() && (pos.getZ() & ~15) == chunk.getMinBlockZ();
	}

	private static void removeChunk(ServerLevel level, ChunkPos chunk) {
		LevelState state = LEVELS.get(level);
		if (state != null) {
			state.containers.chunkUnloaded(chunk);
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
		private final Set<UUID> drops = new HashSet<>();
		private final List<Runnable> callbacks = new ArrayList<>();
	}
}
