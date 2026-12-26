package top.ctnstudio.yearecho.server.firecracker;

import top.ctnstudio.yearecho.util.server.firecracker.FuseInventory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.firecracker.IChainIgnitable;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.SnapCrackerItem;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

class BurstEjection {
	private static final int MAX_PHYSICAL_ENTITIES_PER_SLOT = 6;
	private static final int MAX_ENTITIES_PER_BURST = 16;

	static void scrambleAndEject(ServerLevel level, Container inventory, int size, Vec3 origin,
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
			if (FirecrackerContainerIndex.isExplosiveStack(stack) || stack.is(Items.FIREWORK_ROCKET)) {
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
				FuseInventory.write(single,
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
}
