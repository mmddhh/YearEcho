package top.ctnstudio.yearecho.common.entity.firework;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.common.decoration.IncenseItem;
import top.ctnstudio.yearecho.common.resource.FireworkLocators;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.network.clientbound.TwoStageBurstPayload;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.entity.PropInteractionUtil;
import top.ctnstudio.yearecho.util.firecracker.FireworkFlightUtil;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.util.List;
import java.util.UUID;

public class TwoStageFirecrackerEntity extends FireworkCarrierEntity implements GeoEntity {
	public static final int DEFAULT_FUSE_TICKS = 56;
	public static final int MAX_FLIGHT_TICKS = 28;
	private static final double LAUNCH_SPEED = 0.92;
	private static final double ACCELERATION = 0.04;
	private static final double MAX_SPEED = 1.45;
	private static final double RENDER_DISTANCE_SQR = 16384.0;
	private static final String IGNITED_TAG = "Ignited";
	private static final String FUSE_TICKS_TAG = "FuseTicks";
	private static final String FLIGHT_TICKS_TAG = "FlightTicks";
	private static final String OWNER_TAG = "Owner";

	private static final RawAnimation START_ANIM = RawAnimation.begin().thenPlayAndHold("animation.firecracker_two_stage.start");
	private static final RawAnimation BOOM_ANIM = RawAnimation.begin().thenPlayAndHold("animation.firecracker_two_stage.boom");

	private static final EntityDataAccessor<Boolean> IGNITED = SynchedEntityData.defineId(
			TwoStageFirecrackerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> FUSE_TICKS = SynchedEntityData.defineId(
			TwoStageFirecrackerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FLIGHT_TICKS = SynchedEntityData.defineId(
			TwoStageFirecrackerEntity.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private UUID slimePlacer;

	public TwoStageFirecrackerEntity(EntityType<? extends TwoStageFirecrackerEntity> type, Level level) {
		super(type, level);
	}

	public void markSlimePlacement(UUID placer) {
		slimePlacer = placer;
	}

	@Override
	public boolean isIgnited() {
		return entityData.get(IGNITED);
	}

	public void setIgnited(boolean ignited) {
		entityData.set(IGNITED, ignited);
	}

	@Override
	protected void clearBurningFuse() {
		setIgnited(false);
		setFuseTicks(0);
		ownerUuid = null;
	}

	public void ignite(@Nullable UUID owner) {
		freezePhysicsRotation();
		this.ownerUuid = owner;
		setIgnited(true);
		resetFuseExposure();
		PyroProgress.entityLit(this, owner);
		startFuse(DEFAULT_FUSE_TICKS);
		setFlightTicks(0);
		claimBasin();
	}

	@Override
	public void armChainFuse(ServerLevel server, @Nullable UUID owner, long deadline) {
		if (isRemoved()) {
			return;
		}
		if (!isIgnited()) {
			ignite(owner);
		} else {
			if (owner != null && ownerUuid == null) {
				ownerUuid = owner;
			}
			if (getFuseTicks() == 1) {
				setFuseTicks(2);
			}
		}
		armChainDetonation(deadline);
	}

	@Override
	public int getFuseTicks() {
		return entityData.get(FUSE_TICKS);
	}

	public void setFuseTicks(int fuseTicks) {
		entityData.set(FUSE_TICKS, Math.max(0, fuseTicks));
	}

	@Override
	public int getFlightTicks() {
		return entityData.get(FLIGHT_TICKS);
	}

	public void setFlightTicks(int flightTicks) {
		entityData.set(FLIGHT_TICKS, Math.max(0, flightTicks));
	}

	public Vec3 fuseTipWorldPosition(float partialTick) {
		float elapsedSeconds = fuseAnimationTick(partialTick) / 20.0F;
		Vec3 tip = FireworkLocators.spark("firecracker_two_stage");
		float first = Mth.clamp(elapsedSeconds / 1.5F, 0.0F, 1.0F);
		float second = Mth.clamp(elapsedSeconds - 1.5F, 0.0F, 1.0F);
		Vec3 local = tip.add(0, 3 * second / 16.0, (5 * first + 2 * second) / 16.0);
		return EntityContactBoxes.localToWorldPosition(this, local, partialTick);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(IGNITED, false);
		builder.define(FUSE_TICKS, 0);
		builder.define(FLIGHT_TICKS, 0);
	}

	@Override
	protected boolean shouldSimulatePhysics() {
		return !isIgnited() || getFuseTicks() > 0;
	}

	@Override
	public boolean participatesInObbContact() {
		return shouldSimulatePhysics() && super.participatesInObbContact();
	}

	@Override
	public boolean isPickable() {
		return !isIgnited() && super.isPickable();
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < RENDER_DISTANCE_SQR;
	}

	@Override
	public ItemStack getPickedResult(@NotNull HitResult target) {
		return recoveryStack();
	}

	@Override
	public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
		if (isIgnited()) {
			return InteractionResult.PASS;
		}
		InteractionResult waxing = tryInteractWaxing(player, hand);
		if (waxing.consumesAction()) {
			return waxing;
		}
		ItemStack stack = player.getItemInHand(hand);
		if (FuseIgnitionUtil.isIgniter(stack)) {
			if (level() instanceof ServerLevel server) {
				ignite(player.getUUID());
				if (IncenseItem.isLit(stack)) {
					IncenseItem.litCracker(player);
				}
				FuseIgnitionUtil.consumeIgniter(player, hand, stack);
				YearEchoSounds.ignite(server, this);
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		if (PropInteractionUtil.hasPendingOffhandIgnition(player, hand)) {
			return InteractionResult.PASS;
		}
		return PropInteractionUtil.recover(this, player, hand,
				recoveryStack(),
				SoundEvents.BAMBOO_BREAK, 0.7F, 1.0F);
	}

	@Override
	public boolean hurt(@NotNull DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean skipAttackInteraction(@NotNull Entity attacker) {
		if (!(attacker instanceof Player player)) {
			return super.skipAttackInteraction(attacker);
		}
		if (!isIgnited() && !isAirborne()) {
			PropInteractionUtil.breakByPlayer(this, player,
					recoveryStack(),
					SoundEvents.BAMBOO_BREAK, 0.7F, 1.0F);
		}
		return true;
	}

	@Override
	protected void afterPhysicsTick() {
		super.afterPhysicsTick();
		if (isRemoved()) {
			return;
		}
		if (level() instanceof ServerLevel server) {
			if (FuseIgnitionUtil.isInLavaHazard(server, this)) {
				detonateAerial(server);
				return;
			}
			if (isChainDetonationDue(server)) {
				clearChainDetonation();
				detonateNow(server, ownerUuid);
				return;
			}
			if (isChainDetonationScheduled()) {
				return;
			}
			if (!isIgnited() && FuseIgnitionUtil.isTouchingFireHazard(server, this)) {
				ignite(ownerUuid);
				YearEchoSounds.ignite(server, this);
			}
		}
		if (!isIgnited()) {
			return;
		}
		int fuse = getFuseTicks();
		if (fuse > 0) {
			if (level() instanceof ServerLevel server) {
				if (fuse == getFuseTotalTicks()) {
					FirecrackerExplosion.sendEffect(server, position().add(0, 0.3, 0), Style.TWO_STAGE_PRIME);
				}
				int nextFuse = fuse - 1;
				setFuseTicks(nextFuse);
				if (nextFuse == 0) {
					launchGroundStage(server);
				}
			}
			return;
		}
		if (level().isClientSide) {
			spawnFlightTrail();
			return;
		}
		if (level() instanceof ServerLevel server) {
			setDeltaMovement(FireworkFlightUtil.accelerate(flightDirection(), getDeltaMovement(), ACCELERATION, MAX_SPEED));
			boolean caughtBasin = moveInFlight(server, getDeltaMovement());
			int nextFlight = getFlightTicks() + 1;
			setFlightTicks(nextFlight);
			int maxFlight = MAX_FLIGHT_TICKS + flightDurationBonusTicks(6);
			if (nextFlight >= maxFlight || ((horizontalCollision || verticalCollision) && !caughtBasin)) {
				detonateAerial(server);
			}
		}
	}

	private void launchGroundStage(ServerLevel server) {
		if (!isGlued()) {
			slimePlacer = null;
		}
		detachGlue();
		Vec3 launchPos = position();
		server.gameEvent(this, GameEvent.EXPLODE, launchPos);
		server.playSound(null, launchPos.x, launchPos.y, launchPos.z, SoundEvents.FIREWORK_ROCKET_BLAST,
				SoundSource.BLOCKS, 3.2F, 0.78F + random.nextFloat() * 0.08F);
		server.playSound(null, launchPos.x, launchPos.y, launchPos.z, SoundEvents.FIREWORK_ROCKET_LAUNCH,
				SoundSource.AMBIENT, 2.2F, 1.15F);
		sendTwoStageVisual(server, launchPos, false);

		setDeltaMovement(flightDirection().scale(LAUNCH_SPEED));
		this.hasImpulse = true;
		this.hurtMarked = true;
	}

	public void detonateNow(ServerLevel server, @Nullable UUID owner) {
		if (owner != null) {
			this.ownerUuid = owner;
		}
		detonateAerial(server);
	}

	public void awardSlimePlacement(ServerLevel server) {
		if (isGlued() || getFlightTicks() > 0) {
			PyroProgress.award(server, slimePlacer, "slime_glue_mob_detonate");
		}
	}

	private void detonateAerial(ServerLevel server) {
		Vec3 pos = position();
		server.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
				SoundSource.AMBIENT, 4.2F, 1.15F + random.nextFloat() * 0.1F);
		server.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIREWORK_ROCKET_TWINKLE,
				SoundSource.AMBIENT, 2.6F, 1.25F);
		sendTwoStageVisual(server, pos, true);

		FirecrackerExplosion.burst(server, pos, this, ownerUuid, FirecrackerExplosion.DAMAGE_HEAVY);
		discard();
	}

	private void sendTwoStageVisual(ServerLevel server, Vec3 pos, boolean aerial) {
		PacketDistributor.sendToPlayersTrackingChunk(server, new ChunkPos(BlockPos.containing(pos)),
				new TwoStageBurstPayload(pos, aerial, aerial ? inheritedExplosions() : List.of()));
	}

	private void spawnFlightTrail() {
		Vec3 bottom = barrelPoint(-0.04);
		Vec3 axis = flightDirection();
		Vec3 exhaust = FireworkFlightUtil.exhaust(axis, 0.36);
		for (int i = 0; i < 2; i++) {
			addLocalParticle(ParticleTypes.FIREWORK, bottom, exhaust.add(exhaustSpread(0.025)));
		}
	}

	private float fuseAnimationTick(float partialTick) {
		return (1 - fuseRemainingRatio(partialTick)) * DEFAULT_FUSE_TICKS;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		registerPyroControllers(controllers);
		controllers.add(new AnimationController<>(this, "stage", 0, this::animationPredicate) {
			@Override
			protected double adjustTick(double tick) {
				double elapsed = super.adjustTick(tick);
				// GeckoLib 的实体时钟为 tickCount + partialTick，读档或中途进入视距时也从当前引线帧开始。
				return isIgnited() && getFuseTicks() > 0 ? fuseAnimationTick((float) (tick - tickCount)) : elapsed;
			}
		});
	}

	private PlayState animationPredicate(AnimationState<TwoStageFirecrackerEntity> state) {
		if (!isIgnited()) {
			return PlayState.STOP;
		}
		if (getFuseTicks() > 0) {
			return state.setAndContinue(START_ANIM);
		}
		return state.setAndContinue(BOOM_ANIM);
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animatableCache;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setIgnited(tag.getBoolean(IGNITED_TAG));
		setFuseTicks(tag.getInt(FUSE_TICKS_TAG));
		setFlightTicks(tag.getInt(FLIGHT_TICKS_TAG));
		ownerUuid = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;
		slimePlacer = tag.hasUUID("SlimePlacer") ? tag.getUUID("SlimePlacer") : null;
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean(IGNITED_TAG, isIgnited());
		tag.putInt(FUSE_TICKS_TAG, getFuseTicks());
		tag.putInt(FLIGHT_TICKS_TAG, getFlightTicks());
		if (ownerUuid != null) {
			tag.putUUID(OWNER_TAG, ownerUuid);
		}
		if (slimePlacer != null) {
			tag.putUUID("SlimePlacer", slimePlacer);
		}
	}
}
