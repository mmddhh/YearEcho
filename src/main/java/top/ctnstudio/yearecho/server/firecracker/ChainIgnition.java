package top.ctnstudio.yearecho.server.firecracker;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;
import top.ctnstudio.yearecho.world.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.world.blockentity.firecracker.FuseWireBlockEntity;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.world.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.util.server.firecracker.FuseInventory;

public class ChainIgnition {
	public static void detonate(ServerLevel server, Vec3 center, double power, @Nullable Entity sourceEntity,
			@Nullable UUID ownerUuid, List<BlockPos> affectedBlocks, List<Entity> affectedEntities, boolean zFirst) {
		double chainRadius = Math.max(2.0, power);

		Set<BlockPos> candidateBlocks = new LinkedHashSet<>();
		List<BlockPos> candidateContainers = new ArrayList<>();
		collectChainBlocks(server, center, chainRadius, candidateBlocks, candidateContainers, zFirst);
		List<Entity> candidateEntities = chainEntities(server, sourceEntity, center, chainRadius);

		if (!candidateBlocks.isEmpty()) {
			affectedBlocks.removeIf(candidateBlocks::contains);
		}
		for (BlockPos pos : candidateBlocks) {
			if (!server.hasChunkAt(pos)) {
				continue;
			}
			BlockState state = server.getBlockState(pos);
			if (isChainCandidateBlock(server, pos, state)) {
				igniteChainBlock(server, pos, state, ownerUuid);
			}
		}

		for (BlockPos pos : candidateContainers) {
			if (!server.hasChunkAt(pos)) {
				continue;
			}
			if (server.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container
					&& FirecrackerContainerIndex.isSupported(container)) {
				FirecrackerContainerIndex.triggerByExplosion(server, container, ownerUuid);
			}
		}

		for (Entity entity : candidateEntities) {
			affectedEntities.remove(entity);
			if (entity.isAlive() && !entity.isRemoved() && isChainCandidateEntity(entity)) {
				igniteChainEntity(server, entity, ownerUuid, center);
			}
		}
	}

	private static void collectChainBlocks(ServerLevel server, Vec3 center, double radius,
			Set<BlockPos> blocks, List<BlockPos> containers, boolean zFirst) {
		BlockPos min = BlockPos.containing(center.subtract(radius, radius, radius));
		BlockPos max = BlockPos.containing(center.add(radius, radius, radius));
		// 保留各端原先的触发顺序，betweenClosed 默认先递增 X。
		if (zFirst) {
			min = new BlockPos(min.getZ(), min.getY(), min.getX());
			max = new BlockPos(max.getZ(), max.getY(), max.getX());
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (BlockPos step : BlockPos.betweenClosed(min, max)) {
			BlockPos pos = zFirst ? cursor.set(step.getZ(), step.getY(), step.getX()) : step;
			if (pos.distToCenterSqr(center) > radius * radius || !server.hasChunkAt(pos)) { continue; }

			BlockState state = server.getBlockState(pos);
			if (isChainCandidateBlock(server, pos, state)) {
				blocks.add(pos.immutable());
				continue;
			}
			if (state.hasBlockEntity() && FirecrackerContainerIndex.isSupported(server.getBlockEntity(pos))) {
				containers.add(pos.immutable());
			}
		}
	}

	public static void applyBigRedBlast(ServerLevel server, BigRedFirecracker source, BlastField field,
			double radius, @Nullable UUID owner) {
		Vec3 center = field.origin();
		source.applyStringBlast(server, owner, field, radius);
		for (Entity entity : chainEntities(server, source, center, radius)) {
			if (entity instanceof FireworkTubeEntity || entity instanceof LargeFireworkTubeEntity) { continue; }
			if (entity instanceof ItemEntity drop) {
				ItemStack stack = drop.getItem();
				if (stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get()) || stack.is(YearEchoItems.FIREWORK_TUBE_NORMAL.get())
						|| stack.is(YearEchoItems.FIREWORK_TUBE_LARGE.get())) { continue; }
			}
			if (entity instanceof BigRedFirecracker red) {
				red.applyStringBlast(server, owner, field, radius);
				continue;
			}
			pushFromBigRed(entity, field);
			igniteChainEntity(server, entity, owner, center);
		}
	}

	private static void pushFromBigRed(Entity entity, BlastField field) {
		if (entity instanceof IPhysicsBody body) {
			body.applyBlastImpulse(field, 0.5F, 1);
			return;
		}
		Vec3 impulse = field.impulse(entity.getBoundingBox(), 0.5F);
		entity.push(impulse.x, impulse.y, impulse.z);
		entity.hurtMarked = true;
	}

	private static List<Entity> chainEntities(ServerLevel server, @Nullable Entity sourceEntity, Vec3 center, double chainRadius) {
		double chainRadiusSqr = chainRadius * chainRadius;
		AABB area = new AABB(center, center).inflate(chainRadius);
		List<Entity> candidateEntities = server.getEntities(sourceEntity, area,
				entity -> entity.isAlive() && entity.position().distanceToSqr(center) <= chainRadiusSqr
						&& !(entity instanceof BigRedFirecracker) && isChainCandidateEntity(entity));
		for (var red : BigRedFirecracker.near(server, area)) {
			if (red != sourceEntity && red.within(center, chainRadiusSqr)) {
				candidateEntities.add(red);
			}
		}
		return candidateEntities;
	}

	private static boolean isChainCandidateBlock(ServerLevel server, BlockPos pos, BlockState state) {
		return state.getBlock() instanceof FuseWireBlock && (!state.getValue(FuseWireBlock.LIT)
				|| server.getBlockEntity(pos) instanceof FuseWireBlockEntity wire && wire.isBlastIgnited());
	}

	private static boolean isChainCandidateEntity(Entity entity) {
		BigRedFirecracker red = BigRedFirecracker.from(entity);
		if (red != null) {
			return true;
		}
		if (entity instanceof FireworkCarrierEntity carrier && carrier.isSpentTube()) { return false; }
		if (entity instanceof ThrownFirecracker || entity instanceof ThrownSnapCracker) {
			return true;
		}
		if (entity instanceof FireworkTubeEntity || entity instanceof LargeFireworkTubeEntity
				|| entity instanceof TwoStageFirecrackerEntity) {
			return true;
		}
		if (entity instanceof FirecrackerChainEntity simple) {
			return !simple.isBurning();
		}
		if (entity instanceof ItemEntity drop) {
			return FirecrackerContainerIndex.isExplosiveStack(drop.getItem());
		}
		return false;
	}

	private static void igniteChainBlock(ServerLevel server, BlockPos pos, BlockState state, @Nullable UUID owner) {
		if (state.getBlock() instanceof FuseWireBlock fuseWire && server.getBlockEntity(pos) instanceof FuseWireBlockEntity wire) {
			wire.igniteFromBlast(server, owner, fuseWire.tier().blastFuseTicks());
		}
	}

	private static void igniteChainEntity(ServerLevel server, Entity entity, @Nullable UUID owner, Vec3 center) {
		BigRedFirecracker red = BigRedFirecracker.from(entity);
		if (red != null) {
			red.igniteNear(server, owner, center, BigRedFirecracker.INITIAL_DELAY);
			return;
		}
		if (entity instanceof ThrownFirecracker thrown) {
			if (igniteChainStack(server, thrown.getItem(), owner, thrown::setItem)) { thrown.checkFuse(server); }
			return;
		}
		if (entity instanceof ItemEntity drop) {
			igniteChainStack(server, drop.getItem(), owner, drop::setItem);
			FirecrackerScheduler.itemTicked(server, drop);
			return;
		}
		if (entity instanceof ThrownSnapCracker snap) {
			snap.armChainDetonation(server, owner);
			return;
		}
		if (entity instanceof FirecrackerChainEntity chain) {
			chain.igniteForChain(server, owner);
			return;
		}
		if (entity instanceof FireworkCarrierEntity carrier) {
			carrier.igniteForChainDetonation(server, owner);
		}
	}

	private static boolean igniteChainStack(ServerLevel server, ItemStack stack, @Nullable UUID owner, Consumer<ItemStack> replace) {
		ItemStack lit = FuseStackUtil.igniteForChain(server, stack, owner);
		if (lit == stack) { return false; }

		replace.accept(lit);
		return true;
	}

	public static void fromWire(ServerLevel server, Entity entity, BlockPos worldPosition, @Nullable UUID ownerUuid) {
		BigRedFirecracker red = BigRedFirecracker.from(entity);
		if (red != null) {
			// 以引线的位置选择最近的节段，使火从实际接触处开始传递。
			red.igniteNear(server, ownerUuid, worldPosition.getCenter(), 1);
			return;
		}
		if (entity instanceof ThrownFirecracker thrown && !thrown.isLit()) {
			ItemStack lit = thrown.getItem().copyWithCount(1);
			FuseInventory.write(lit, FuseState.ignite(server, ownerUuid, 1));
			thrown.setItem(lit);
			PyroProgress.fuseLit(server, FuseStackUtil.explosiveFuse(lit));
			thrown.checkFuse(server);
			YearEchoSounds.ignite(server, thrown);
			return;
		}
		if (entity instanceof FirecrackerChainEntity simple && !simple.isBurning()) {
			simple.igniteFromWire(server, ownerUuid);
			return;
		}
		if (entity instanceof RocketChairEntity chair) {
			chair.launch();
			return;
		}
		if (entity instanceof FireworkCarrierEntity carrier && !carrier.isIgnited() && !carrier.isSpentTube()) {
			carrier.igniteFromWire(ownerUuid);
			YearEchoSounds.ignite(server, carrier);
		}
	}
}
