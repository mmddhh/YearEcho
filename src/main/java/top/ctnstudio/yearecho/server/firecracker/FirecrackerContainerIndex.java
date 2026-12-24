package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.firecracker.IChainIgnitable;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.api.tick.StackTicker;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.SnapCrackerItem;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class FirecrackerContainerIndex {
	private static final int MAX_PHYSICAL_ENTITIES_PER_SLOT = 6;
	private static final int MAX_ENTITIES_PER_BURST = 16;

	private final Set<BlockPos> dirtyContainers = new HashSet<>();
	private final Set<ChunkPos> loadedChunks = new HashSet<>();
	private final FuseDeadlines deadlines = new FuseDeadlines();

	public static void triggerByExplosion(
			ServerLevel level,
			RandomizableContainerBlockEntity container,
			@Nullable UUID owner) {
		if (container.isRemoved() || !isSupported(container) || container.getLootTable() != null) {
			return;
		}
		BlockPos pos = container.getBlockPos();
		boolean triggeredAny = false;

		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.isEmpty() || !isExplosiveStack(stack)) {
				continue;
			}
			ItemStack lit = FuseStackUtil.igniteForChain(level, stack, owner);
			if (lit != stack) {
				setContainerItem(container, slot, lit);
				triggeredAny = true;
			}
		}
		if (triggeredAny) {
			container.setChanged();
			FirecrackerScheduler.containerChanged(level, pos, container);
		}
	}

	public static boolean isExplosiveStack(ItemStack stack) {
		if (ShowItems.isSpentTube(stack)) {
			return false;
		}
		return FirecrackerItem.canLight(stack)
				|| stack.getItem() instanceof SnapCrackerItem
				|| stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get())
				|| stack.is(YearEchoItems.FIREWORK_TUBE_NORMAL.get())
				|| stack.is(YearEchoItems.FIREWORK_TUBE_LARGE.get())
				|| stack.is(YearEchoItems.FIRECRACKER_TWO_STAGE.get())
				|| stack.is(YearEchoItems.BIG_RED_FIRECRACKER.get());
	}

	public static void detonateStackBurst(
			ServerLevel level,
			Vec3 center,
			int count,
			boolean matchCracker,
			@Nullable UUID owner) {
		detonateStackBurst(level, center, count, matchCracker ? Style.MATCH : Style.STANDARD, owner);
	}

	private static void detonateStackBurst(ServerLevel level, Vec3 center, int count, Style style, @Nullable UUID owner) {
		int pops = Math.min(4, 1 + Math.max(0, count - 1) / 4);
		RandomSource random = level.getRandom();
		for (int index = 0; index < pops; index++) {
			Vec3 pos = index == 0 ? center : center.add(
					(random.nextDouble() - 0.5) * 0.45,
					random.nextDouble() * 0.35,
					(random.nextDouble() - 0.5) * 0.45);
			if (style == Style.MATCH) {
				FirecrackerExplosion.burstLight(level, pos, null, owner, Style.MATCH);
			} else {
				FirecrackerExplosion.burst(level, pos, null, owner, style);
			}
		}
	}

	static void settleStack(ServerLevel level, Vec3 center, ItemStack stack, FuseState fuse, @Nullable BlockPos container) {
		PyroProgress.settle(level, fuse, stack.is(YearEchoItemTags.FIRECRACKERS), container,
				() -> detonateContainerExplosiveStack(level, center, stack, stack.getCount(), fuse.owner()));
	}

	public static void detonateContainerExplosiveStack(
			ServerLevel level,
			Vec3 center,
			ItemStack stack,
			int count, @Nullable UUID owner) {
		if (stack.is(YearEchoItems.FIRECRACKER_LARGE.get())) {
			FirecrackerExplosion.burstLargeCracker(level, center, null, owner);
		} else {
			if (stack.getItem() instanceof FirecrackerItem) {
				Style style = FirecrackerItem.isMatchCracker(stack) ? Style.MATCH
						: FirecrackerExplosion.ordinaryStyle(FuseStackUtil.explosiveFuse(stack));
				detonateStackBurst(level, center, count, style, owner);
			} else {
			if (stack.getItem() instanceof SnapCrackerItem) {
					int pops = Math.min(4, 1 + Math.max(0, count - 1) / 4);
					for (int i = 0; i < pops; i++) {
						FirecrackerExplosion.burstLight(level, center, null, owner, Style.SNAP);
					}
				} else {
				if (stack.is(YearEchoItems.FIRECRACKER_CHAIN.get())
							|| stack.is(YearEchoItems.BIG_RED_FIRECRACKER.get())) {
						FirecrackerChainEntity.trigger(level, center, owner, FirecrackerChainEntity.popped(stack));
					} else {
					if (stack.is(YearEchoItems.FIREWORK_TUBE_LARGE.get())) {
							FirecrackerExplosion.burst(level, center, null, owner, FirecrackerExplosion.DAMAGE_PEAK, Style.FIREWORK);
						} else {
							FirecrackerExplosion.burst(level, center, null, owner, FirecrackerExplosion.DAMAGE_HEAVY, Style.FIREWORK);
						}
				}
			}
		}
		}
	}

	public static void scrambleAndEjectPlayer(ServerLevel level, Player player, int stackCount) {
		if (player.level() != level || !player.isAlive() || player.isSpectator()) {
			return;
		}
		Inventory inventory = player.getInventory();
		int mainSize = inventory.items.size();
		int bonus = Math.max(0, stackCount - 1) / 6;
		scrambleAndEject(level, inventory, mainSize, player.position().add(0.0, 1.0, 0.0),
				player.getUUID(), bonus, 0.62, 0.38);
		player.containerMenu.broadcastChanges();
	}

	private static void scrambleAndEject(
			ServerLevel level,
			RandomizableContainerBlockEntity container,
			BlockPos pos,
			@Nullable UUID owner) {
		if (container.isRemoved() || container.getLootTable() != null) {
			return;
		}
		Vec3 origin = new Vec3(pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5);
		scrambleAndEject(level, container, container.getContainerSize(), origin, owner, 0, 0.50, 0.34);
		if (owner != null) {
			ServerPlayer ownerPlayer = level.getServer().getPlayerList().getPlayer(owner);
			if (ownerPlayer != null) {
				YearEchoCriteriaTriggers.CHEST_PRANK.get().trigger(ownerPlayer);
			}
		}
	}

	private static void scrambleAndEject(ServerLevel level, Container inventory, int size, Vec3 origin,
	                                     @Nullable UUID owner, int bonus, double spread, double upward) {
		RandomSource random = level.getRandom();
		List<ItemStack> contents = new ArrayList<>(size);
		for (int slot = 0; slot < size; slot++) {
			contents.add(inventory.getItem(slot).copy());
		}
		for (int index = size - 1; index > 0; index--) {
			Collections.swap(contents, index, random.nextInt(index + 1));
		}
		List<Integer> prioritySlots = new ArrayList<>();
		List<Integer> ordinarySlots = new ArrayList<>();
		for (int slot = 0; slot < size; slot++) {
			ItemStack stack = contents.get(slot);
			inventory.setItem(slot, stack);
			if (stack.isEmpty()) {
				continue;
			}
			if (isExplosiveStack(stack) || stack.is(Items.FIREWORK_ROCKET)) {
				prioritySlots.add(slot);
			} else {
				ordinarySlots.add(slot);
			}
		}
		int ordinaryLimit = Math.min(8, 2 + random.nextInt(3) + bonus);
		int slots = Math.min(MAX_ENTITIES_PER_BURST, Math.max(prioritySlots.size(), ordinaryLimit));
		prioritySlots.addAll(ordinarySlots);
		slots = Math.min(slots, prioritySlots.size());
		int budget = MAX_ENTITIES_PER_BURST;
		for (int index = 0; index < slots; index++) {
			int slot = prioritySlots.get(index);
			ItemStack stack = inventory.getItem(slot).copy();
			inventory.setItem(slot, ItemStack.EMPTY);
			int reserved = slots - index - 1;
			budget -= ejectItemPhysically(level, origin, stack, owner, random, spread, upward, budget - reserved);
			if (!stack.isEmpty()) {
				inventory.setItem(slot, stack);
			}
		}
		inventory.setChanged();
	}

	private static int ejectItemPhysically(ServerLevel level, Vec3 spawnBase, ItemStack stack,
	                                       @Nullable UUID owner, RandomSource random, double spread, double upward, int budget) {
		boolean specialized = stack.getItem() instanceof SnapCrackerItem || PropPlacement.isPlaceable(stack);
		int singles = specialized ? Math.min(stack.getCount(), MAX_PHYSICAL_ENTITIES_PER_SLOT) : 0;
		if (budget > 1 && stack.getCount() > budget) {
			singles = Math.min(singles, budget - 1);
		}
		int spawned = 0;
		while (!stack.isEmpty() && spawned < budget) {
			Vec3 origin = spawnBase.add((random.nextDouble() - 0.5) * 0.35,
					random.nextDouble() * 0.25, (random.nextDouble() - 0.5) * 0.35);
			Vec3 velocity = new Vec3((random.nextDouble() - 0.5) * spread,
					upward + random.nextDouble() * 0.24, (random.nextDouble() - 0.5) * spread);
			if (singles > 0 && spawnPhysicalProp(level, origin, velocity, stack.copyWithCount(1), owner, random)) {
				stack.shrink(1);
				singles--;
				spawned++;
				continue;
			}
			PhysicsItemEntity drop = PhysicsItemEntity.create(level, stack, 20);
			drop.setPos(origin.x, origin.y, origin.z);
			drop.setOldPosAndRot();
			drop.launchWithSpin(velocity, random, 28.0F);
			if (!level.addFreshEntity(drop)) {
				ItemEntity fallback = new ItemEntity(level, origin.x, origin.y, origin.z, stack.copy());
				fallback.setDeltaMovement(velocity);
				fallback.setPickUpDelay(20);
				if (!level.addFreshEntity(fallback)) {
					return spawned;
				}
			}
			stack.setCount(0);
			spawned++;
		}
		return spawned;
	}

	private static boolean spawnPhysicalProp(ServerLevel level, Vec3 origin, Vec3 velocity, ItemStack single,
	                                         @Nullable UUID owner, RandomSource random) {
		Entity entity;
		if (single.getItem() instanceof SnapCrackerItem) {
			ThrownSnapCracker snap = new ThrownSnapCracker(YearEchoEntityTypes.FIRECRACKER_SNAP.get(), level);
			snap.setItem(single);
			entity = snap;
		} else {
			if (single.getItem() instanceof FirecrackerItem && FuseStackUtil.fuse(single) == null
					&& random.nextFloat() < 0.45F) {
				int duration = FirecrackerItem.isMatchCracker(single)
						? FuseState.MATCH_CRACKER_DURATION : FuseState.STANDARD_DURATION;
				int remaining = Math.max(8, 1 + random.nextInt(duration));
				single.set(YearEchoDataComponents.FUSE.get(),
						FuseState.ignite(level, owner, duration).withRemaining(FuseState.now(level), remaining));
			}
			entity = PropPlacement.create(level, single, null);
		}
		entity.setPos(origin.x, origin.y, origin.z);
		entity.setOldPosAndRot();
		if (entity instanceof IPhysicsBody body) {
			body.launchWithSpin(velocity, random, 26.0F);
		} else {
			entity.setDeltaMovement(velocity);
		}
		if (!level.addFreshEntity(entity)) {
			return false;
		}
		if (entity instanceof ThrownFirecracker cracker) {
			cracker.checkFuse(level);
		} else {
			if (entity instanceof IChainIgnitable ignitable) {
				FuseState fuse = FuseStackUtil.explosiveFuse(single);
				if (fuse != null) {
					ignitable.armChainFuse(level, fuse.owner(), fuse.deadline());
				}
			}
		}
		return true;
	}

	private static void setContainerItem(Container container, int slot, ItemStack stack) {
		container.setItem(slot, stack);
		if (container instanceof HopperBlockEntity) {
			container.setChanged();
		}
	}

	public static boolean isSupported(@Nullable BlockEntity blockEntity) {
		return blockEntity instanceof DecoratedPotBlockEntity
				|| blockEntity instanceof ChestBlockEntity
				|| blockEntity instanceof BarrelBlockEntity
				|| blockEntity instanceof HopperBlockEntity;
	}

	public void markDirty(BlockPos pos) {
		dirtyContainers.add(pos.immutable());
	}

	public void chunkLoaded(ChunkPos chunk) {
		loadedChunks.add(chunk);
	}

	public void chunkUnloaded(ChunkPos chunk) {
		loadedChunks.remove(chunk);
		dirtyContainers.removeIf(pos -> FirecrackerScheduler.inChunk(pos, chunk));
		deadlines.unload(chunk.x, chunk.z);
	}

	public void consumeDue(ServerLevel level, long now, Set<UUID> consumed, List<Runnable> bursts) {
		if (dirtyContainers.isEmpty() && loadedChunks.isEmpty() && !deadlines.hasDue(now)) {
			return;
		}
		Set<BlockPos> candidates = new HashSet<>(dirtyContainers);
		dirtyContainers.clear();
		addRestoredContainers(level, candidates);
		deadlines.drainDue(now, candidates);

		for (BlockPos pos : candidates) {
			deadlines.cancel(pos);
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
			BlockEntity block = chunk == null ? null : chunk.getBlockEntity(pos);
			if (!(block instanceof RandomizableContainer container) || block.isRemoved() || !isSupported(block) || container.getLootTable() != null) {
				continue;
			}
			scanContainer(level, container, now, consumed, bursts);
		}
	}

	private void addRestoredContainers(ServerLevel level, Set<BlockPos> candidates) {
		for (ChunkPos pos : List.copyOf(loadedChunks)) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
			if (chunk != null) {
				candidates.addAll(chunk.getBlockEntitiesPos());
				loadedChunks.remove(pos);
			}
		}
	}

	private void scanContainer(
			ServerLevel level,
			RandomizableContainer container,
			long now,
			Set<UUID> consumed,
			List<Runnable> bursts) {
		BlockPos pos = container.getBlockPos();
		long next = Long.MAX_VALUE;
		StackTicker ticker = null;
		var component = YearEchoDataComponents.FUSE.get();

		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.isEmpty() || !stack.has(component)) {
				continue;
			}
			FuseState storedFuse = FuseStackUtil.fuse(stack);
			if (storedFuse != null && storedFuse.wasEnvironmentExposed()) {
				stack = stack.copy();
				FuseExposure.clearEnvironmentExposure(stack);
				setContainerItem(container, slot, stack);
			}
			FuseState fuse = FuseStackUtil.explosiveFuse(stack);
			if (fuse == null) {
				continue;
			}
			if (!fuse.isDue(now)) {
				next = Math.min(next, fuse.deadline());
				continue;
			}
			if (ticker == null) {
				ticker = containerTicker(level, container, now, consumed, bursts);
			}
			ticker.tickSlot(container, slot);
		}
		if (next != Long.MAX_VALUE) {
			deadlines.schedule(pos, next);
		}
	}

	private static StackTicker containerTicker(ServerLevel level, RandomizableContainer container, long now,
			Set<UUID> consumed, List<Runnable> bursts) {
		BlockPos pos = container.getBlockPos();
		Vec3 center = Vec3.atCenterOf(pos);
		boolean[] scrambled = {false};
		return FirecrackerScheduler.fuseTicker(now, consumed, (stack, triggered) -> {
			ItemStack snapshot = stack.copy();
			bursts.add(() -> {
				settleStack(level, center, snapshot, triggered, pos);
				if (!scrambled[0] && container instanceof RandomizableContainerBlockEntity storage) {
					scrambled[0] = true;
					scrambleAndEject(level, storage, pos, triggered.owner());
				}
			});
		});
	}
}
