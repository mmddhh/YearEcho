package top.ctnstudio.yearecho.util.server.firecracker;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseTiming;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerContainerIndex;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;

import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public class FuseStackUtil {
	public static @Nullable FuseState explosiveFuse(ItemStack stack) {
		return FirecrackerContainerIndex.isExplosiveStack(stack) ? FuseInventory.read(stack) : null;
	}

	public static @Nullable FuseState fuse(ItemStack stack) {
		return stack.getItem() instanceof SparklerItem
				? FuseInventory.read(stack)
				: explosiveFuse(stack);
	}

	public static ItemStack igniteForChain(ServerLevel level, ItemStack stack, @Nullable UUID owner) {
		long now = FuseState.now(level);
		FuseState existing = FuseInventory.read(stack);
		FuseState next;
		if (existing == null) {
			int duration = FirecrackerItem.isMatchCracker(stack)
					? FuseState.MATCH_CRACKER_DURATION : FuseState.STANDARD_DURATION;
			next = FuseState.igniteFromBlast(now, owner, duration);
			PyroProgress.fuseLit(level, next);
		} else {
			if (!FuseTiming.needsShorterFuse(existing.deadline(), now)) {
				if (existing.wasEnvironmentExposed()) {
					return stack;
				}
				next = existing;
			} else {
				next = existing.owner() == null && owner != null
						? new FuseState(existing.id(), existing.duration(), now + FuseState.DEFAULT_BLAST_DURATION, owner)
						: existing.withRemaining(now, FuseState.DEFAULT_BLAST_DURATION);
			}
		}

		ItemStack lit = stack.copy();
		FuseInventory.write(lit, next.withEnvironmentExposed(true));
		return lit;
	}

	public static boolean consume(
			ItemStack stack,
			@Nullable FuseState fuse,
			long now,
			Set<UUID> consumed,
			Consumer<ItemStack> write,
			Consumer<FuseState> trigger) {
		if (fuse == null || !fuse.isDue(now)) {
			return false;
		}
		boolean first = consumed.add(fuse.id());
		ItemStack remainder = FirecrackerContainerIndex.isExplosiveStack(stack)
				? ItemStack.EMPTY
				: stack.copyWithCount(stack.getCount() - 1);
		if (!remainder.isEmpty()) {
			FuseInventory.clear(remainder);
		}
		write.accept(remainder);
		if (first) {
			trigger.accept(fuse);
		}
		return true;
	}
}
