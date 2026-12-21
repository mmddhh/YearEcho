package top.ctnstudio.yearecho.common.blockentity.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.block.firecracker.BigRedCrackerBlock;
import top.ctnstudio.yearecho.common.block.firecracker.FirecrackerBlock;
import top.ctnstudio.yearecho.common.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.common.block.firework.FirecrackerChainBlock;
import top.ctnstudio.yearecho.common.block.firework.FireworkTubeBlock;
import top.ctnstudio.yearecho.common.block.firework.LargeFireworkTubeBlock;
import top.ctnstudio.yearecho.common.block.firework.TwoStageFirecrackerBlock;
import top.ctnstudio.yearecho.common.blockentity.geo.GeoPropBlockEntity;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.common.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.common.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.common.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@SuppressWarnings("deprecation")
public final class FuseWireBlockEntity extends BlockEntity {
	private static final String BURNING_TAG = "Burning";
	private static final String ARM_ENTRY_TICKS_TAG = "ArmEntryTicks";
	private static final String ELAPSED_TICKS_TAG = "ElapsedTicks";
	private static final String ACTIVATED_CENTER_TAG = "ActivatedCenter";
	private static final String PROPAGATED_MASK_TAG = "PropagatedMask";
	private static final String OWNER_TAG = "Owner";
	private static final String BLAST_BURN_TICKS_TAG = "BlastBurnTicks";
	private static final String BLAST_IGNITION_TICK_TAG = "BlastIgnitionTick";

	private final int[] armEntryTicks = {-1, -1, -1, -1};
	private final float[] outwardArrivals = new float[4];
	private final float[] armFinishes = new float[4];
	private boolean burning;
	private @Nullable BlockState timingState;
	private float centerArrival;
	private float burnDuration;

	private int elapsedTicks;
	private int blastBurnTicks;
	private long ignitionTick = Long.MIN_VALUE;
	private boolean activatedCenter;
	private int propagatedMask;
	@Nullable
	private UUID ownerUuid;

	private boolean clientBurning;
	private boolean clientFinished;
	private @Nullable ClientIgnitionBatch clientIgnitionBatch;
	private boolean clientPredictionRolledBack;
	private int clientTicks;
	private int clientPropagatedMask;

	public FuseWireBlockEntity(BlockPos pos, BlockState state) {
		super(YearEchoBlockEntityTypes.FUSE_WIRE.get(), pos, state);
	}

	public static float armLength(RedstoneSide side) {
		return switch (side) {
			case NONE -> 0.0F;
			case SIDE -> 0.5F;
			case UP -> 1.5F;
		};
	}

	public boolean extinguish(ServerLevel server) {
		if (!burning || isRemoved()) return false;
		BlockState unlit = getBlockState().setValue(FuseWireBlock.LIT, false);
		if (!server.setBlock(worldPosition, unlit, Block.UPDATE_CLIENTS)) return false;
		burning = false;
		ownerUuid = null;
		PyroProgress.stopWire(server, worldPosition);
		blastBurnTicks = 0;
		elapsedTicks = 0;
		activatedCenter = false;
		propagatedMask = 0;
		resetArmEntries();
		setChanged();
		server.sendBlockUpdated(worldPosition, unlit, unlit, Block.UPDATE_CLIENTS);
		return true;
	}

	public boolean isBurning() {
		return level != null && level.isClientSide ? clientBurning : burning;
	}

	public boolean isClientFinished() {
		return clientFinished;
	}

	public int getArmEntryTick(Direction dir) {
		return dir.getAxis().isHorizontal() ? armEntryTicks[dir.get2DDataValue()] : -1;
	}

	public boolean hasAnyEdgeEntry() {
		for (int t : armEntryTicks) {
			if (t >= 0) {
				return true;
			}
		}
		return false;
	}

	public int getTierBurnTicks() {
		return getBlockState().getBlock() instanceof FuseWireBlock wire
				? wire.tier().burnTicks() : FuseWireBlock.Tier.GREEN.burnTicks();
	}

	public boolean isBlastIgnited() {
		return blastBurnTicks > 0;
	}

	public float armTravelTicks(float length) {
		return isBlastIgnited() ? blastBurnTicks : length * Math.max(1, getTierBurnTicks());
	}

	public RedstoneSide sideFor(Direction dir) {
		BlockState state = getBlockState();
		if (!(state.getBlock() instanceof FuseWireBlock)) {
			return RedstoneSide.NONE;
		}
		return state.getValue(FuseWireBlock.propertyFor(dir));
	}

	public float centerArriveTicks() {
		refreshBurnTiming();
		return centerArrival;
	}

	public float armOutwardArriveTicks(Direction dir) {
		if (!dir.getAxis().isHorizontal()) {
			return -1.0F;
		}
		refreshBurnTiming();
		return outwardArrivals[dir.get2DDataValue()];
	}

	public float armFinishTicks(Direction dir) {
		if (!dir.getAxis().isHorizontal()) {
			return -1.0F;
		}
		refreshBurnTiming();
		return armFinishes[dir.get2DDataValue()];
	}

	public float totalBurnTicks() {
		refreshBurnTiming();
		return burnDuration;
	}

	private void refreshBurnTiming() {
		BlockState state = getBlockState();
		if (timingState == state) {
			return;
		}
		int tierBurnTicks = getTierBurnTicks();
		float tierTicks = Math.max(1, tierBurnTicks);
		float earliest = Float.POSITIVE_INFINITY;
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			int entryTick = armEntryTicks[dir.get2DDataValue()];
			if (entryTick >= 0) {
				float len = armLength(sideFor(dir));
				float arrive = entryTick + (len > 0.0F ? len : 0.5F) * tierTicks;
				earliest = Math.min(earliest, arrive);
			}
		}
		centerArrival = Float.isFinite(earliest) ? earliest : 0.0F;
		float maxTicks = centerArrival;
		boolean anyArm = false;
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			int index = dir.get2DDataValue();
			float length = armLength(sideFor(dir));
			if (length <= 0.0F) {
				outwardArrivals[index] = -1.0F;
				armFinishes[index] = -1.0F;
				continue;
			}
			int entryTick = armEntryTicks[index];
			float travelTicks = armTravelTicks(length);
			if (entryTick < 0) {
				outwardArrivals[index] = centerArrival + travelTicks;
				armFinishes[index] = outwardArrivals[index];
			} else {
				outwardArrivals[index] = -1.0F;
				float inwardArrival = entryTick + travelTicks;
				armFinishes[index] = centerArrival < inwardArrival
						? (entryTick + centerArrival + travelTicks) * 0.5F : inwardArrival;
			}
			anyArm = true;
			maxTicks = Math.max(maxTicks, armFinishes[index]);
		}
		if (!anyArm && maxTicks <= 0.0F) {
			maxTicks = isBlastIgnited() ? blastBurnTicks : Math.max(1.0F, tierBurnTicks * 0.5F);
		}
		burnDuration = Math.max(1.0F, maxTicks);
		timingState = state;
	}

	private void resetArmEntries() {
		Arrays.fill(armEntryTicks, -1);
		timingState = null;
	}

	private void setArmEntryTick(int index, int tick) {
		armEntryTicks[index] = tick;
		timingState = null;
	}

	public float clientElapsedTicks(long clientGameTime, float partialTick) {
		if (!clientBurning) {
			return 0.0F;
		}
		return Mth.clamp(clientTicks + partialTick, 0.0F, totalBurnTicks());
	}

	public void startBurningClientLocal(@Nullable Direction entry) {
		startBurningClientLocal(entry, null);
	}

	private void startBurningClientLocal(@Nullable Direction entry, @Nullable ClientIgnitionBatch batch) {
		if (level == null || !level.isClientSide || isRemoved()) {
			return;
		}
		if (clientFinished) {
			return;
		}
		if (clientBurning) {
			if (entry != null && (batch == null || batch == clientIgnitionBatch)) {
				addEdgeEntryClientLocal(entry);
			}
			return;
		}
		clientBurning = true;
		ignitionTick = level.getGameTime();
		clientIgnitionBatch = entry == null ? new ClientIgnitionBatch(this) : batch;
		if (clientIgnitionBatch != null) {
			clientIgnitionBatch.members.add(this);
		}
		clientTicks = 0;
		clientPropagatedMask = 0;
		resetArmEntries();
		if (entry != null && entry.getAxis().isHorizontal()) {
			int idx = entry.get2DDataValue();
			setArmEntryTick(idx, 0);
			clientPropagatedMask |= (1 << idx);
		}
		setClientLit(true);
	}

	public void addEdgeEntryClientLocal(Direction entry) {
		if (!clientBurning || clientFinished || isBlastIgnited() || !entry.getAxis().isHorizontal()) {
			return;
		}
		int idx = entry.get2DDataValue();
		if (sideFor(entry) == RedstoneSide.NONE || armEntryTicks[idx] >= 0) {
			return;
		}
		setArmEntryTick(idx, clientTicks);
		clientPropagatedMask |= (1 << idx);
	}

	public void tickClient(Level clientLevel) {
		if (!clientBurning || isRemoved()) {
			return;
		}
		checkClientIgnitionRejection();
		if (!clientBurning || clientFinished || clientLevel.getGameTime() == ignitionTick) {
			return;
		}
		clientTicks++;

		if (isBlastIgnited()) {
			clientFinished = clientTicks >= blastBurnTicks;
			return;
		}

		propagateArms(clientLevel, clientTicks, false);
		if (clientTicks >= totalBurnTicks()) {
			propagateArms(clientLevel, clientTicks, true);
			clientFinished = true;
		}
	}

	private void checkClientIgnitionRejection() {
		ClientIgnitionBatch batch = clientIgnitionBatch;
		if (batch != null && batch.root == this && !getBlockState().getValue(FuseWireBlock.LIT)) {
			batch.finish(true);
		}
	}

	private void setClientLit(boolean lit) {
		BlockState state = getBlockState();
		if (level != null && state.getBlock() instanceof FuseWireBlock && state.getValue(FuseWireBlock.LIT) != lit) {
			level.setBlock(worldPosition, state.setValue(FuseWireBlock.LIT, lit),
					Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private void resetClientBurning() {
		clientBurning = false;
		clientFinished = false;
		clientTicks = 0;
		clientPropagatedMask = 0;
		blastBurnTicks = 0;
		resetArmEntries();
	}

	private boolean igniteClientNeighborWire(Level clientLevel, BlockPos nextPos, Direction entryFrom) {
		if (!clientLevel.hasChunkAt(nextPos)) {
			return false;
		}
		if (clientLevel.getBlockEntity(nextPos) instanceof FuseWireBlockEntity wire) {
			wire.startBurningClientLocal(entryFrom, clientIgnitionBatch);
			return true;
		}
		return false;
	}

	public boolean startBurningFromEdge(ServerLevel server, @Nullable Direction entry, @Nullable UUID owner) {
		if (burning) {
			return entry != null && addEdgeEntry(server, entry);
		}
		return startBurning(server, entry, owner, 0);
	}

	public boolean igniteFromBlast(ServerLevel server, @Nullable UUID owner, int duration) {
		return !burning && !isRemoved() && startBurning(server, null, owner, duration);
	}

	private boolean startBurning(
			ServerLevel server,
			@Nullable Direction entry,
			@Nullable UUID owner,
			int blastDuration) {
		this.blastBurnTicks = blastDuration;
		this.ignitionTick = server.getGameTime();
		this.burning = true;
		resetArmEntries();
		this.elapsedTicks = 0;
		this.activatedCenter = false;
		this.propagatedMask = 0;
		if (entry != null && entry.getAxis().isHorizontal()) {
			int idx = entry.get2DDataValue();
			setArmEntryTick(idx, 0);
			this.propagatedMask |= (1 << idx);
		}
		this.ownerUuid = owner;
		PyroProgress.startWire(server, worldPosition, owner);
		return commitLitState(server);
	}

	public boolean addEdgeEntry(ServerLevel server, Direction entry) {
		if (!burning
				|| isBlastIgnited()
				|| isRemoved()
				|| !entry.getAxis().isHorizontal()) {
			return false;
		}
		int idx = entry.get2DDataValue();
		if (sideFor(entry) == RedstoneSide.NONE || armEntryTicks[idx] >= 0) {
			return false;
		}
		setArmEntryTick(idx, elapsedTicks);
		propagatedMask |= (1 << idx);
		setChanged();
		BlockState state = getBlockState();
		server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
		return true;
	}

	public boolean startBurningAtPoint(ServerLevel server, float hitX, float hitZ, @Nullable UUID owner) {
		return startBurningFromEdge(server, null, owner);
	}

	private boolean commitLitState(ServerLevel server) {
		BlockState oldState = getBlockState();
		BlockState litState = oldState.setValue(FuseWireBlock.LIT, true);
		server.setBlock(worldPosition, litState, Block.UPDATE_CLIENTS);
		setChanged();
		return true;
	}

	public void tickServer(ServerLevel server) {
		// A newly lit neighbor may still have its block entity tick ahead of it.
		if (!burning || isRemoved() || server.getGameTime() == ignitionTick) return;
		PyroProgress.advanceWire(server, worldPosition, ownerUuid, () -> advanceWire(server));
	}

	private void advanceWire(ServerLevel server) {
		if (isBlastIgnited()) {
			elapsedTicks = (int) Math.clamp(server.getGameTime() - ignitionTick, 0L, blastBurnTicks);
			if (elapsedTicks >= blastBurnTicks) {
				finishAndRemove(server);
			}
			return;
		}
		elapsedTicks++;

		if (!activatedCenter && elapsedTicks >= centerArriveTicks()) {
			activatedCenter = true;
			activateCenterTargets(server);
		}

		propagateArms(server, elapsedTicks, false);
		if (elapsedTicks >= totalBurnTicks()) {
			finishAndRemove(server);
		}
	}

	private void propagateArms(Level world, int elapsed, boolean finishing) {
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			int index = dir.get2DDataValue();
			int bit = 1 << index;
			int mask = world.isClientSide ? clientPropagatedMask : propagatedMask;
			if ((mask & bit) != 0) {
				continue;
			}
			if (finishing) {
				if (sideFor(dir) == RedstoneSide.NONE || armEntryTicks[index] >= 0) {
					continue;
				}
			} else {
				float arrival = armOutwardArriveTicks(dir);
				if (arrival < 0.0F || elapsed < arrival) {
					continue;
				}
			}
			if (world.isClientSide) {
				clientPropagatedMask |= bit;
			} else {
				propagatedMask |= bit;
			}
			propagateDirection(world, dir);
		}
	}

	private void propagateDirection(Level world, Direction dir) {
		BlockPos sidePos = worldPosition.relative(dir);
		Direction entry = dir.getOpposite();
		boolean canClimb = sideFor(dir) == RedstoneSide.UP && FuseWireBlock.isOpenToWire(world, worldPosition.above());
		if (propagateTo(world, sidePos, entry)) {
			return;
		}
		if (canClimb) {
			propagateTo(world, sidePos.above(), entry);
		}
		if (FuseWireBlock.isOpenToWire(world, sidePos)) {
			propagateTo(world, sidePos.below(), entry);
		}
	}

	private boolean propagateTo(Level world, BlockPos nextPos, Direction entryFrom) {
		if (!(world instanceof ServerLevel server)) {
			return igniteClientNeighborWire(world, nextPos, entryFrom);
		}
		activateTargetBlock(server, nextPos);
		if (!server.hasChunkAt(nextPos)) {
			return false;
		}
		BlockState nextState = server.getBlockState(nextPos);
		if (nextState.getBlock() instanceof FuseWireBlock) {
			return FuseWireBlock.ignite(server, nextPos, entryFrom, ownerUuid);
		}
		return false;
	}

	private void finishAndRemove(ServerLevel server) {
		if (!activatedCenter) {
			activatedCenter = true;
			activateCenterTargets(server);
		}
		propagateArms(server, elapsedTicks, true);
		burning = false;
		PyroProgress.stopWire(server, worldPosition);
		if (server.removeBlock(worldPosition, false)) {
			server.sendParticles(ParticleTypes.SMOKE,
					worldPosition.getX() + 0.5, worldPosition.getY() + 0.08, worldPosition.getZ() + 0.5,
					4, 0.14, 0.04, 0.14, 0.01);
		}
	}

	private void activateCenterTargets(ServerLevel server) {
		activateTargetBlock(server, worldPosition.above());
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			if (sideFor(dir) == RedstoneSide.NONE) {
				activateTargetBlock(server, worldPosition.relative(dir));
			}
		}
		AABB activationBox = getBlockState().getShape(server, worldPosition).bounds().move(worldPosition).inflate(0.1);
		List<Entity> entities = server.getEntities((Entity) null, activationBox, Entity::isAlive);
		for (Entity entity : entities) {
			activateTargetEntity(server, entity);
		}
	}

	private void activateTargetBlock(ServerLevel server, BlockPos pos) {
		if (!server.hasChunkAt(pos)) {
			return;
		}
		BlockState state = server.getBlockState(pos);
		if (state.getBlock() instanceof BigRedCrackerBlock) {
			BigRedCrackerBlock.ignite(server, pos, ownerUuid);
			return;
		}
		Block block = state.getBlock();
		switch (block) {
			case FirecrackerBlock ignored -> {
				if (!state.getValue(FirecrackerBlock.LIT)
						&& server.getBlockEntity(pos) instanceof FirecrackerBlockEntity blockEntity) {
					blockEntity.ignite(server, ownerUuid);
					YearEchoSounds.ignite(server, pos);
				}
				return;
			}
			case FirecrackerChainBlock simple -> {
				if (server.removeBlock(pos, false)) {
					FirecrackerChainBlock.spawnBurningString(server, Vec3.atBottomCenterOf(pos), ownerUuid);
				}
				return;
			}
			case TntBlock ignored -> {
				block.onCaughtFire(state, server, pos, null, ownerUuid == null ? null : server.getServer().getPlayerList().getPlayer(ownerUuid));
				server.removeBlock(pos, false);
				return;
			}
			default -> {
			}
		}
		GeoPropBlockEntity propBlock = server.getBlockEntity(pos) instanceof GeoPropBlockEntity geo ? geo : null;
		switch (block) {
			case FireworkTubeBlock ignored -> {
				FireworkTubeEntity firework = new FireworkTubeEntity(YearEchoEntityTypes.FIREWORK_TUBE_NORMAL.get(), server);
				firework.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				firework.setWaterproof(state.getValue(FirecrackerWaterproof.COATED));
				if (propBlock != null) {
					firework.setFireworks(propBlock.getFireworks());
				}
				firework.ignite(ownerUuid);
				if (firework.replaceBlockAndClaimBasin(server, pos, state)) {
					PyroProgress.entityLit(firework, ownerUuid);
					YearEchoSounds.ignite(server, pos);
				}
			}
			case LargeFireworkTubeBlock bigFireworkBlock -> {
				LargeFireworkTubeEntity firework = new LargeFireworkTubeEntity(YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(), server);
				firework.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				firework.setWaterproof(state.getValue(FirecrackerWaterproof.COATED));
				if (propBlock != null) {
					firework.setFireworks(propBlock.getFireworks());
				}
				firework.ignite(ownerUuid);
				if (firework.replaceBlockAndClaimBasin(server, pos, state)) {
					PyroProgress.entityLit(firework, ownerUuid);
					YearEchoSounds.ignite(server, pos);
				}
			}
			case TwoStageFirecrackerBlock twoStageFirecrackerBlock -> {
				TwoStageFirecrackerEntity firecracker = new TwoStageFirecrackerEntity(
						YearEchoEntityTypes.FIRECRACKER_TWO_STAGE.get(), server);
				firecracker.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				firecracker.setWaterproof(state.getValue(FirecrackerWaterproof.COATED));
				if (propBlock != null) {
					firecracker.setFireworks(propBlock.getFireworks());
				}
				firecracker.ignite(ownerUuid);
				if (firecracker.replaceBlockAndClaimBasin(server, pos, state)) {
					PyroProgress.entityLit(firecracker, ownerUuid);
					YearEchoSounds.ignite(server, pos);
				}
			}
			default -> {
			}
		}
	}

	private void activateTargetEntity(ServerLevel server, Entity entity) {
		switch (entity) {
			case ThrownFirecracker thrown when !thrown.isLit() -> {
				ItemStack lit = thrown.getItem().copyWithCount(1);
				lit.set(YearEchoDataComponents.FUSE.get(), FuseState.ignite(server, ownerUuid, thrown.fuseDuration()));
				thrown.setItem(lit);
				PyroProgress.fuseLit(server, FuseStackUtil.explosiveFuse(lit));
				thrown.checkFuse(server);
				YearEchoSounds.ignite(server, thrown);
			}
			case FirecrackerChainEntity simple when !simple.isBurning() -> simple.ignite(server, ownerUuid);
			case FireworkTubeEntity festival when !festival.isIgnited() -> {
				festival.ignite(ownerUuid);
				YearEchoSounds.ignite(server, festival);
			}
			case LargeFireworkTubeEntity rideable when !rideable.isIgnited() -> {
				rideable.ignite(ownerUuid);
				YearEchoSounds.ignite(server, rideable);
			}
			case TwoStageFirecrackerEntity twoStage when !twoStage.isIgnited() -> {
				twoStage.ignite(ownerUuid);
				YearEchoSounds.ignite(server, twoStage);
			}
			case null, default -> {
			}
		}
	}

	@Override
	protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putBoolean(BURNING_TAG, burning);
		tag.putIntArray(ARM_ENTRY_TICKS_TAG, armEntryTicks);
		tag.putInt(ELAPSED_TICKS_TAG, elapsedTicks);
		tag.putBoolean(ACTIVATED_CENTER_TAG, activatedCenter);
		tag.putInt(PROPAGATED_MASK_TAG, propagatedMask);
		if (isBlastIgnited()) {
			tag.putInt(BLAST_BURN_TICKS_TAG, blastBurnTicks);
			tag.putLong(BLAST_IGNITION_TICK_TAG, ignitionTick);
		}
		if (ownerUuid != null) {
			tag.putUUID(OWNER_TAG, ownerUuid);
		}
	}

	@Override
	protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
		super.loadAdditional(tag, registries);
		boolean serverBurning = tag.getBoolean(BURNING_TAG);
		int[] savedEntries = tag.getIntArray(ARM_ENTRY_TICKS_TAG);
		int serverElapsed = tag.getInt(ELAPSED_TICKS_TAG);
		int serverPropagated = tag.getInt(PROPAGATED_MASK_TAG);
		int serverBlastBurnTicks = serverBurning ? Math.max(0, tag.getInt(BLAST_BURN_TICKS_TAG)) : 0;
		boolean blastTimingChanged = blastBurnTicks != serverBlastBurnTicks;

		burning = serverBurning;
		blastBurnTicks = serverBlastBurnTicks;
		ignitionTick = tag.getLong(BLAST_IGNITION_TICK_TAG);
		elapsedTicks = serverElapsed;
		activatedCenter = tag.getBoolean(ACTIVATED_CENTER_TAG);
		propagatedMask = serverPropagated;
		ownerUuid = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;

		if (level != null && level.isClientSide) {
			if (serverBurning) {
				ClientIgnitionBatch batch = clientIgnitionBatch;
				if (batch != null) {
					if (batch.root == this) {
						batch.finish(false);
					} else {
						batch.forget(this);
					}
				}
				if (clientPredictionRolledBack) {
					clientPredictionRolledBack = false;
					if (!isRemoved() && level.getBlockEntity(worldPosition) == this) {
						setClientLit(true);
					}
				}
				if (blastTimingChanged || (!clientBurning && !clientFinished)) {
					resetArmEntries();
					System.arraycopy(savedEntries, 0, armEntryTicks, 0, Math.min(4, savedEntries.length));
					clientBurning = true;
					clientTicks = serverElapsed;
					clientPropagatedMask = serverPropagated;
					clientFinished = clientTicks >= totalBurnTicks();
				} else if (clientBurning && !clientFinished) {
					for (int i = 0; i < Math.min(4, savedEntries.length); i++) {
						if (savedEntries[i] >= 0 && armEntryTicks[i] < 0) {
							setArmEntryTick(i, clientTicks);
							clientPropagatedMask |= (1 << i);
						}
					}
				}
			} else if (!clientBurning) {
				resetClientBurning();
			} else {
				checkClientIgnitionRejection();
			}
			return;
		}

		resetArmEntries();
		System.arraycopy(savedEntries, 0, armEntryTicks, 0, Math.min(4, savedEntries.length));
		if (serverBurning && !clientBurning) {
			clientBurning = true;
			clientTicks = serverElapsed;
			clientPropagatedMask = serverPropagated;
			clientFinished = clientTicks >= totalBurnTicks();
		}
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		ClientIgnitionBatch batch = clientIgnitionBatch;
		if (batch != null) {
			if (batch.root == this) {
				batch.finish(true);
			} else {
				batch.forget(this);
			}
		}
	}

	@Override
	public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	private static final class ClientIgnitionBatch {
		private final FuseWireBlockEntity root;
		private final Set<FuseWireBlockEntity> members = new LinkedHashSet<>();

		private ClientIgnitionBatch(FuseWireBlockEntity root) {
			this.root = root;
		}

		private void forget(FuseWireBlockEntity wire) {
			members.remove(wire);
			wire.clientIgnitionBatch = null;
		}

		private void finish(boolean rollback) {
			List<FuseWireBlockEntity> predicted = List.copyOf(members);
			members.clear();
			Level clientLevel = root.level;
			for (FuseWireBlockEntity wire : predicted) {
				if (wire.clientIgnitionBatch != this) {
					continue;
				}
				wire.clientIgnitionBatch = null;
				if (rollback && !wire.burning && !wire.isRemoved() && clientLevel != null
						&& wire.level == clientLevel && clientLevel.hasChunkAt(wire.worldPosition)
						&& clientLevel.getBlockEntity(wire.worldPosition) == wire) {
					wire.resetClientBurning();
					wire.clientPredictionRolledBack = true;
					wire.setClientLit(false);
				}
			}
		}
	}
}
