package top.ctnstudio.yearecho.common.entity.firework;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.api.firecracker.ChainIgnitable;
import top.ctnstudio.yearecho.common.decoration.IncenseItem;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.item.firecracker.FirecrackerChainItem;
import top.ctnstudio.yearecho.common.resource.FireworkLocators;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerScheduler;
import top.ctnstudio.yearecho.server.firecracker.FuseExposure;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.entity.PropInteractionUtil;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.util.ArrayList;
import java.util.UUID;

public final class FirecrackerChainEntity extends PhysicsPropEntity implements GeoEntity, ChainIgnitable {
	public static final int STRING_CRACKER_COUNT = FireworkLocators.BURSTS.size();
	public static final int STRING_POP_INTERVAL_TICKS = 2;
	public static final int SECTIONS = 6;
	public static final int PER_SECTION = STRING_CRACKER_COUNT / SECTIONS;
	private static final String ITEM_TAG = "Item";
	private static final String BURNING_TAG = "Burning";
	private static final String POPPED_COUNT_TAG = "PoppedCount";
	private static final String NEXT_POP_DELAY_TAG = "NextPopDelay";
	private static final String OWNER_TAG = "Owner";
	private static final long UNSET_CHAIN_TRIGGER_TICK = Long.MIN_VALUE;
	private static final String CHAIN_TRIGGER_TICK_TAG = "ChainTriggerTick";
	private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(
			FirecrackerChainEntity.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<Boolean> BURNING = SynchedEntityData.defineId(
			FirecrackerChainEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> POPPED_COUNT = SynchedEntityData.defineId(
			FirecrackerChainEntity.class, EntityDataSerializers.INT);
	private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
	private static final EntityDataAccessor<Long> NEXT_POP = SynchedEntityData.defineId(
			FirecrackerChainEntity.class, EntityDataSerializers.LONG);
	private int nextPopDelay;
	private ChainBodyPhysics body;
	private int simulatedPops;
	private boolean environmentExposed;
	private long chainTriggerTick = UNSET_CHAIN_TRIGGER_TICK;
	@Nullable
	private UUID burnOwner;
	private UUID slimePlacer;

	public FirecrackerChainEntity(EntityType<? extends FirecrackerChainEntity> type, Level level) {
		super(type, level);
	}

	public static FirecrackerChainEntity create(Level level, ItemStack stack) {
		EntityType<FirecrackerChainEntity> type = YearEchoEntityTypes.FIRECRACKER_CHAIN.get();
		FirecrackerChainEntity entity = new FirecrackerChainEntity(type, level);
		entity.setItem(stack);
		return entity;
	}

	public static int popped(ItemStack stack) {
		return FirecrackerChainItem.popped(stack);
	}

	// 背包已满时无法再容纳一个物品栈。先扣除本次点燃的一挂，
	// 让剩余爆响跟随手部，未点燃的挂鞭留在原槽位。
	public static void burnSingle(ServerLevel server, Player player, InteractionHand hand, ItemStack single) {
		player.getCooldowns().addCooldown(single.getItem(), FirecrackerChainItem.remaining(single) * STRING_POP_INTERVAL_TICKS);
		continueSingle(server, player, hand, single, FuseState.now(server));
	}

	public static void trigger(ServerLevel server, Vec3 origin, UUID owner, int popped) {
		YearEchoSounds.ignite(server, origin);
		if (popped == 0) {
			PyroProgress.stringPop(server, null, owner);
		}
		Vec3 base = origin.add(0, -0.5, 0);
		for (int index = popped; index < FireworkLocators.BURSTS.size(); index++) {
			int delay = (index - popped) * FirecrackerChainEntity.STRING_POP_INTERVAL_TICKS;
			Vec3 pos = base.add(FireworkLocators.BURSTS.get(index));
			boolean finale = index == FireworkLocators.BURSTS.size() - 1;
			scheduleDelayed(server, delay, () -> FirecrackerExplosion.burstLight(server, pos, null, owner,
					finale ? Style.STRING_FINALE : Style.STRING_POP));
		}
	}

	private static void scheduleDelayed(ServerLevel server, int delayTicks, Runnable action) {
		if (delayTicks <= 0) {
			action.run();
			return;
		}
		FirecrackerScheduler.queue(server, () -> scheduleDelayed(server, delayTicks - 1, action));
	}

	private static void continueSingle(ServerLevel server, Player player, InteractionHand hand, ItemStack single, long due) {
		if (!player.isAlive() || player.level() != server) {
			return;
		}
		if (FuseExposure.tickStack(server, single, player) && !single.has(YearEchoDataComponents.FUSE)) {
			player.getInventory().placeItemBackInInventory(single);
			player.getCooldowns().removeCooldown(YearEchoItems.FIRECRACKER_CHAIN.get());
			return;
		}
		if (FuseState.now(server) >= due) {
			popHeld(server, single, single.get(YearEchoDataComponents.FUSE), FuseExposure.handPoint(player, hand));
			if (single.isEmpty()) {
				return;
			}
			due += STRING_POP_INTERVAL_TICKS;
		}
		long next = due;
		FirecrackerScheduler.queue(server, () -> continueSingle(server, player, hand, single, next));
	}

	public static void startHeld(ServerLevel server, Player player, ItemStack stack) {
		if (!stack.is(YearEchoItems.FIRECRACKER_CHAIN.get())) {
			return;
		}
		if (player.getMainHandItem() != stack && player.getOffhandItem() != stack) {
			return;
		}
		FuseState fuse = stack.get(YearEchoDataComponents.FUSE);
		if (fuse == null) {
			return;
		}
		int duration = (FirecrackerChainItem.remaining(stack) - 1) * STRING_POP_INTERVAL_TICKS;
		stack.set(YearEchoDataComponents.FUSE, new FuseState(fuse.id(), Math.max(1, duration),
				FuseState.now(server) + duration, fuse.owner()));
		popHeld(server, stack, fuse, grip(player, stack));
	}

	public static boolean isPopping(ItemStack stack) {
		FuseState fuse = stack.get(YearEchoDataComponents.FUSE);
		if (fuse == null || fuse.isBlastIgnited()) {
			return false;
		}
		int initialPops = fuse.duration() / STRING_POP_INTERVAL_TICKS;
		return initialPops >= FirecrackerChainItem.remaining(stack) && initialPops < STRING_CRACKER_COUNT;
	}

	public static boolean tickHeld(ServerLevel server, Player player, ItemStack stack, long now) {
		FuseState fuse = stack.get(YearEchoDataComponents.FUSE);
		if (fuse == null) {
			return false;
		}
		if (!isPopping(stack)) {
			startHeld(server, player, stack);
			return true;
		}
		int afterNext = FirecrackerChainItem.remaining(stack) - 1;
		if (now < fuse.deadline() - (long) afterNext * STRING_POP_INTERVAL_TICKS) {
			return false;
		}
		popHeld(server, stack, fuse, grip(player, stack));
		return true;
	}

	private static Vec3 grip(Player player, ItemStack stack) {
		if (player.getMainHandItem() == stack) {
			return FuseExposure.handPoint(player, InteractionHand.MAIN_HAND);
		}
		if (player.getOffhandItem() == stack) {
			return FuseExposure.handPoint(player, InteractionHand.OFF_HAND);
		}
		return player.getEyePosition();
	}

	private static void popHeld(ServerLevel server, ItemStack stack, FuseState fuse, Vec3 grip) {
		int index = popped(stack);
		Vec3 point = grip.add(0, -1, 0).add(FireworkLocators.BURSTS.get(index));
		if (index == 0) {
			PyroProgress.settle(server, fuse, true, null, () -> PyroProgress.stringPop(server, null, fuse.owner()));
		}
		boolean finale = index + 1 == STRING_CRACKER_COUNT;
		// 手持时只发送声音和粒子效果。
		FirecrackerExplosion.sendEffect(server, point, finale ? Style.STRING_FINALE : Style.STRING_POP);
		if (finale) {
			stack.setCount(0);
		} else {
			FirecrackerChainItem.setRemaining(stack, STRING_CRACKER_COUNT - index - 1);
		}
	}

	public void markSlimePlacement(UUID placer) {
		slimePlacer = placer;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ITEM, ItemStack.EMPTY);
		builder.define(BURNING, false);
		builder.define(POPPED_COUNT, 0);
		builder.define(NEXT_POP, 0L);
	}

	public float remainingPopTicks(float partial) {
		return isBurning() ? Math.max(0, entityData.get(NEXT_POP) - level().getGameTime() - partial) : 0;
	}

	private void schedulePop(int delay) {
		nextPopDelay = delay;
		entityData.set(NEXT_POP, Math.max(level().getGameTime(), chainTriggerTick) + delay);
	}

	public boolean isBurning() {
		return entityData.get(BURNING);
	}

	public int getPoppedCount() {
		return entityData.get(POPPED_COUNT);
	}

	public AABB localContactBounds() {
		return YearEchoEntityTypes.FIRECRACKER_CHAIN_BOUNDS;
	}

	public double modelHeight() {
		return localContactBounds().getYsize();
	}

	public Vec3 localTop() {
		return new Vec3(0.0, modelHeight(), 0.0);
	}

	private void setItem(ItemStack stack) {
		ItemStack item = stack.copyWithCount(1);
		item.remove(YearEchoDataComponents.FUSE);
		entityData.set(ITEM, item);
		entityData.set(POPPED_COUNT, popped(item));
	}

	public ItemStack recoveryStack() {
		ItemStack item = entityData.get(ITEM);
		ItemStack result = item.isEmpty() ? new ItemStack(YearEchoItems.FIRECRACKER_CHAIN.get()) : item.copyWithCount(1);
		FirecrackerChainItem.setRemaining(result, STRING_CRACKER_COUNT - getPoppedCount());
		return result;
	}

	public void ignite(ServerLevel server, @Nullable UUID owner) {
		if (isRemoved() || isBurning()) {
			return;
		}
		environmentExposed = false;
		this.burnOwner = owner;
		YearEchoSounds.ignite(server, this);
		entityData.set(BURNING, true);
		PyroProgress.entityLit(this, burnOwner);
		schedulePop(STRING_POP_INTERVAL_TICKS);
	}

	public void igniteFromWire(ServerLevel server, @Nullable UUID owner) {
		if (isRemoved() || isBurning()) {
			return;
		}
		ignite(server, owner);
		schedulePop(1);
	}

	public void resume(ServerLevel server, FuseState fuse) {
		ignite(server, fuse.owner());
		int untilNext = fuse.remaining(FuseState.now(server))
				- (STRING_CRACKER_COUNT - 1 - getPoppedCount()) * STRING_POP_INTERVAL_TICKS;
		schedulePop(Math.clamp(untilNext, 1, STRING_POP_INTERVAL_TICKS));
	}

	public void igniteForChain(ServerLevel server, @Nullable UUID owner) {
		igniteForChainDetonation(server, owner);
	}

	@Override
	public void armChainFuse(ServerLevel server, @Nullable UUID owner, long targetTick) {
		if (isRemoved() || isBurning()) {
			return;
		}
		if (owner != null) {
			burnOwner = owner;
		}
		environmentExposed = false;
		entityData.set(BURNING, true);
		PyroProgress.entityLit(this, burnOwner);
		if (chainTriggerTick == UNSET_CHAIN_TRIGGER_TICK || targetTick < chainTriggerTick) {
			chainTriggerTick = targetTick;
		}
		schedulePop(STRING_POP_INTERVAL_TICKS);
	}

	public void detonateNow(ServerLevel server, @Nullable UUID owner) {
		if (isRemoved()) {
			return;
		}
		ignite(server, owner);
	}

	public ChainBodyPhysics chainBody() {
		if (body == null) {
			resetChainBody();
		}
		copyPhysicsRotation(body.orientation);
		return body;
	}

	public void resetChainBody() {
		Vec3 top = EntityContactBoxes.localToWorldPosition(this, localTop(), 1);
		Vec3 down = EntityContactBoxes.localToWorldVector(this, new Vec3(0, -1, 0), 1);
		if (body == null) {
			body = new ChainBodyPhysics(top, down);
		} else {
			body.reset(top, down);
		}
		simulatedPops = getPoppedCount();
	}

	private void tickChain() {
		var chain = chainBody();
		Vec3 top = EntityContactBoxes.localToWorldPosition(this, localTop(), 1);
		var bounds = chain.bounds(top).inflate(0.25);
		var blocks = new ArrayList<AABB>();
		boolean pinned = isGlued() || isAirborne();
		for (var shape : level().getBlockCollisions(this, bounds)) {
			for (var box : shape.toAabbs()) {
				blocks.add(box.inflate(ChainBodyPhysics.NODE_RADIUS));
				if (box.minY >= top.y - 1E-5 && box.distanceToSqr(top) < 0.01) {
					pinned = true;
				}
			}
		}
		for (var living : level().getEntitiesOfClass(LivingEntity.class, bounds, entity -> !entity.isSpectator())) {
			Vec3 motion = living.position().subtract(living.xo, living.yo, living.zo);
			if (motion.horizontalDistanceSqr() > 1E-6) {
				chain.brush(living.getBoundingBox(), motion);
			}
		}
		while (simulatedPops < getPoppedCount()) {
			chain.recoil(SECTIONS - 1 - simulatedPops / PER_SECTION,
					getUUID().getLeastSignificantBits() ^ (simulatedPops * 0x9E3779B97F4A7C15L));
			simulatedPops++;
		}
		chain.advance(top, EntityContactBoxes.localToWorldVector(this, new Vec3(0, -1, 0), 1), pinned, blocks);
	}

	public Vec3 burstPosition(int index) {
		return chainBody().locator(SECTIONS - 1 - index / PER_SECTION, FireworkLocators.BURSTS.get(index), 1);
	}

	public Vec3 sparkPosition() {
		return chainBody().locator(SECTIONS - 1, FireworkLocators.CHAIN_SPARK, 1);
	}

	@Override
	protected void afterPhysicsTick() {
		if (isRemoved()) {
			return;
		}
		tickChain();
		if (!(level() instanceof ServerLevel server)) {
			return;
		}
		if (!isBurning() && FuseIgnitionUtil.isInLavaHazard(server, this)) {
			detonateNow(server, burnOwner);
			return;
		}
		if (chainTriggerTick != UNSET_CHAIN_TRIGGER_TICK) {
			if (FuseState.now(server) < chainTriggerTick) {
				return;
			}
			chainTriggerTick = UNSET_CHAIN_TRIGGER_TICK;
		}
		if (!isBurning() && FuseIgnitionUtil.isTouchingFireHazard(server, this)) {
			ignite(server, burnOwner);
		}
		if (!isBurning()) {
			return;
		}
		if (!FirecrackerWaterproof.isWaterproof(entityData.get(ITEM))) {
			float chance = FuseExposure.exposure(server, position(), getBoundingBox());
			boolean wasExposed = environmentExposed;
			environmentExposed = chance > 0;
			if (environmentExposed && !wasExposed && FuseExposure.roll(server, chance, position())) {
				entityData.set(BURNING, false);
				return;
			}
		}
		if (nextPopDelay > 0 && --nextPopDelay > 0) {
			return;
		}
		int popped = getPoppedCount();
		if (popped >= STRING_CRACKER_COUNT) {
			discard();
			return;
		}
		Vec3 popPos = burstPosition(popped);
		boolean finale = popped == STRING_CRACKER_COUNT - 1;
		entityData.set(POPPED_COUNT, popped + 1);
		if (popped == 0) {
			PyroProgress.stringPop(server, this, burnOwner);
			if (isGlued()) {
				PyroProgress.award(server, slimePlacer, "slime_glue_wall_ceiling");
			}
		}
		FirecrackerExplosion.burstLight(server, popPos, this, burnOwner, finale ? Style.STRING_FINALE : Style.STRING_POP);
		if (finale) {
			discard();
		} else {
			schedulePop(STRING_POP_INTERVAL_TICKS);
		}
	}

	@Override
	public boolean skipAttackInteraction(@NotNull Entity attacker) {
		if (!(attacker instanceof Player player)) {
			return super.skipAttackInteraction(attacker);
		}
		if (!isAirborne() && !isBurning()) {
			PropInteractionUtil.breakByPlayer(this, player, recoveryStack(),
					SoundEvents.BAMBOO_BREAK, 0.7F, 1.0F);
		}
		return true;
	}

	@Override
	public ItemStack getPickedResult(@NotNull HitResult target) {
		return recoveryStack();
	}

	@Override
	public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
		if (isRemoved() || player.isSpectator() || isBurning()) {
			return InteractionResult.PASS;
		}
		ItemStack stack = player.getItemInHand(hand);
		ItemStack item = recoveryStack();
		InteractionResult waxing = PropInteractionUtil.tryWaxOrUnwax(this, player, hand,
				FirecrackerWaterproof.hasCoating(item), coated -> setItem(coated
						? FirecrackerWaterproof.applyCoating(item) : FirecrackerWaterproof.removeCoating(item)));
		if (waxing.consumesAction()) {
			return waxing;
		}
		if (FuseIgnitionUtil.isIgniter(stack)) {
			if (level() instanceof ServerLevel server) {
				if (IncenseItem.isLit(stack)) {
					IncenseItem.litCracker(player);
				}
				FuseIgnitionUtil.consumeIgniter(player, hand, stack);
				ignite(server, player.getUUID());
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		if (PropInteractionUtil.hasPendingOffhandIgnition(player, hand)) {
			return InteractionResult.PASS;
		}
		return PropInteractionUtil.recover(this, player, hand, item, SoundEvents.BAMBOO_BREAK, 0.7F, 1.0F);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains(ITEM_TAG)) {
			setItem(ItemStack.parseOptional(registryAccess(), tag.getCompound(ITEM_TAG)));
		}
		entityData.set(BURNING, tag.getBoolean(BURNING_TAG));
		entityData.set(POPPED_COUNT, Math.max(0, Math.min(STRING_CRACKER_COUNT, tag.getInt(POPPED_COUNT_TAG))));
		environmentExposed = tag.getBoolean("EnvironmentExposed");
		burnOwner = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;
		slimePlacer = tag.hasUUID("SlimePlacer") ? tag.getUUID("SlimePlacer") : null;
		chainTriggerTick = tag.contains(CHAIN_TRIGGER_TICK_TAG, Tag.TAG_LONG)
				? tag.getLong(CHAIN_TRIGGER_TICK_TAG) : UNSET_CHAIN_TRIGGER_TICK;
		schedulePop(tag.getInt(NEXT_POP_DELAY_TAG));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.put(ITEM_TAG, recoveryStack().save(registryAccess()));
		tag.putBoolean(BURNING_TAG, isBurning());
		tag.putInt(POPPED_COUNT_TAG, getPoppedCount());
		tag.putInt(NEXT_POP_DELAY_TAG, nextPopDelay);
		tag.putBoolean("EnvironmentExposed", environmentExposed);
		if (chainTriggerTick != UNSET_CHAIN_TRIGGER_TICK) {
			tag.putLong(CHAIN_TRIGGER_TICK_TAG, chainTriggerTick);
		}
		if (burnOwner != null) {
			tag.putUUID(OWNER_TAG, burnOwner);
		}
		if (slimePlacer != null) {
			tag.putUUID("SlimePlacer", slimePlacer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animatableCache;
	}
}
