package top.ctnstudio.yearecho.common.entity.firework;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.mixin.entity.FireworkRocketAccessor;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.entity.PropInteractionUtil;
import top.ctnstudio.yearecho.util.firecracker.FireworkFlightUtil;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.util.UUID;
import java.util.function.BiConsumer;

public class FireworkTubeEntity extends FireworkCarrierEntity implements GeoEntity {
	private static BiConsumer<Entity, ItemStack> rocketBloom;
	public static final int DEFAULT_FUSE_TICKS = 16;
	public static final int MAX_FLIGHT_TICKS = 36;
	private static final double LAUNCH_SPEED = 0.72;
	private static final double ACCELERATION = 0.035;
	private static final double MAX_SPEED = 1.25;
	private static final double RENDER_DISTANCE_SQR = 16384.0;
	private static final String IGNITED_TAG = "Ignited";
	private static final String FUSE_TICKS_TAG = "FuseTicks";
	private static final String FLIGHT_TICKS_TAG = "FlightTicks";
	private static final String OWNER_TAG = "Owner";
	private static final EntityDataAccessor<Boolean> IGNITED = SynchedEntityData.defineId(
			FireworkTubeEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> FUSE_TICKS = SynchedEntityData.defineId(
			FireworkTubeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FLIGHT_TICKS = SynchedEntityData.defineId(
			FireworkTubeEntity.class, EntityDataSerializers.INT);
	private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
	@Nullable
	private UUID ownerUuid;

	public FireworkTubeEntity(EntityType<? extends FireworkTubeEntity> type, Level level) {
		super(type, level);
	}

	public boolean isLongTube() {
		return getType() == YearEchoEntityTypes.FIREWORK_TUBE_LONG.get();
	}

	public boolean isRocket() {
		return getType() == YearEchoEntityTypes.FIREWORK_ROCKET.get();
	}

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
		if (isSpentTube()) {
			return;
		}
		freezePhysicsRotation();
		this.ownerUuid = owner;
		setIgnited(true);
		resetFuseExposure();
		PyroProgress.entityLit(this, owner);
		startFuse(DEFAULT_FUSE_TICKS);
		setFlightTicks(0);
		if (!isSalvo()) {
			claimBasin();
		}
	}

	@Override
	public void armChainFuse(ServerLevel server, @Nullable UUID owner, long deadline) {
		if (isRemoved() || isSpentTube()) {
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

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(IGNITED, false);
		builder.define(FUSE_TICKS, 0);
		builder.define(FLIGHT_TICKS, 0);
	}

	@Override
	protected boolean shouldSimulatePhysics() {
		return !mounted() && (isSalvo() ? !isIgnited() : !isIgnited() || getFuseTicks() > 0);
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
		if (mounted() && player.getItemInHand(hand).isEmpty() && adjustRack(player, hand, recoveryStack())) {
			return InteractionResult.SUCCESS;
		}
		if (isIgnited()) {
			return InteractionResult.PASS;
		}
		InteractionResult waxing = tryInteractWaxing(player, hand);
		if (waxing.consumesAction()) {
			return waxing;
		}
		ItemStack stack = player.getItemInHand(hand);
		if (FuseIgnitionUtil.isIgniter(stack)) {
			if (isSpentTube()) {
				return InteractionResult.PASS;
			}
			if (level() instanceof ServerLevel server) {
				ignite(player.getUUID());
				FuseIgnitionUtil.consumeIgniter(player, hand, stack);
				YearEchoSounds.ignite(server, this);
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		if (PropInteractionUtil.hasPendingOffhandIgnition(player, hand)) {
			return InteractionResult.PASS;
		}
		return PropInteractionUtil.recover(this, player, hand, recoveryStack(),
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
			PropInteractionUtil.breakByPlayer(this, player, recoveryStack(),
					SoundEvents.BAMBOO_BREAK, 0.7F, 1.0F);
		}
		return true;
	}

	@Override
	protected void afterPhysicsTick() {
		super.afterPhysicsTick();
		if (isSalvo()) {
			if (isRemoved() || isSpentTube()) {
				return;
			}
			if (level() instanceof ServerLevel server) {
				if (isChainDetonationDue(server) || FuseIgnitionUtil.isInLavaHazard(server, this)) {
					clearChainDetonation();
					if (!isIgnited()) {
						ignite(ownerUuid);
					}
					setFuseTicks(0);
				} else {
					if (!isIgnited() && FuseIgnitionUtil.isTouchingFireHazard(server, this)) {
						ignite(ownerUuid);
						YearEchoSounds.ignite(server, this);
					}
				}
				if (isIgnited() && !isChainDetonationScheduled()) {
					if (getFuseTicks() > 0) {
						setFuseTicks(getFuseTicks() - 1);
					}
					if (getFuseTicks() == 0) {
						advanceSalvo(server, ownerUuid);
					}
				}
			}
			return;
		}
		if (isRemoved()) {
			return;
		}
		if (level() instanceof ServerLevel server) {
			if (FuseIgnitionUtil.isInLavaHazard(server, this)) {
				explode(server);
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
				int nextFuse = fuse - 1;
				setFuseTicks(nextFuse);
				if (nextFuse == 0) {
					launch(server);
				}
			}
			return;
		}
		if (level().isClientSide) {
			spawnFlightTrail();
			return;
		}
		if (level() instanceof ServerLevel server) {
			var shot = rocketShot();
			Vec3 movement = getDeltaMovement();
			int deadline = MAX_FLIGHT_TICKS + flightDurationBonusTicks(10);
			if (shot == null) {
				movement = FireworkFlightUtil.accelerate(flightDirection(), movement, ACCELERATION, MAX_SPEED);
			} else {
				deadline = shot.trigger() == FireworkProgram.Trigger.TIMER ? (shot.flight() + 1) * 10 : 120;
				movement = switch (shot.trigger()) {
					case APEX -> movement.add(0, -0.05, 0);
					case IMPACT -> movement.add(0, -0.04, 0);
					case TIMER -> movement;
				};
			}
			setDeltaMovement(movement);
			boolean carrying = moveInFlight(server, movement);
			setFlightTicks(getFlightTicks() + 1);
			boolean triggered = shot != null && switch (shot.trigger()) {
				case APEX -> getDeltaMovement().y <= 0.0;
				case IMPACT -> !carrying && (horizontalCollision || verticalCollision);
				case TIMER -> false;
			};
			if (triggered || getFlightTicks() >= deadline) {
				explode(server);
			}
		}
	}

	private void launch(ServerLevel server) {
		sendLaunchVisual(server, position());
		detachGlue();
		releaseRack();
		var shot = rocketShot();
		setDeltaMovement(flightDirection().scale(shot == null ? LAUNCH_SPEED : shot.speed() / 10.0));
		this.hasImpulse = true;
		this.hurtMarked = true;
		server.playSound(null, getX(), getY(), getZ(), YearEchoSounds.FIREWORK_LAUNCH.get(),
				SoundSource.AMBIENT, 1.0F, 1.0F);
	}

	public void detonateNow(ServerLevel server, @Nullable UUID owner) {
		if (owner != null) {
			this.ownerUuid = owner;
		}
		if (isSalvo()) {
			if (!isIgnited()) {
				ignite(owner);
			}
			setFuseTicks(0);
		} else {
			explode(server);
		}
	}

	private void explode(ServerLevel server) {
		var owner = ownerUuid == null ? null : server.getEntity(ownerUuid);
		server.broadcastEntityEvent(this, (byte) 17);
		gameEvent(GameEvent.EXPLODE, owner);
		if (!inheritedExplosions().isEmpty()) {
			var damageSource = new FireworkRocketEntity(server, owner, getX(), getY(), getZ(), recoveryStack());
			((FireworkRocketAccessor) damageSource).yearEcho$damage();
		}
		PyroProgress.bloom(server, this, ownerUuid);
		discard();
	}

	public static void setRocketBloom(BiConsumer<Entity, ItemStack> bloom) {
		rocketBloom = bloom;
	}

	@Override
	public void handleEntityEvent(byte event) {
		if (event == 17 && isRocket() && level().isClientSide()) {
			rocketBloom.accept(this, recoveryStack());
			return;
		}
		super.handleEntityEvent(event);
	}

	private void spawnFlightTrail() {
		Vec3 bottom = barrelPoint(-0.04);
		Vec3 axis = flightDirection();
		Vec3 exhaust = FireworkFlightUtil.exhaust(axis, 0.32);
		for (int i = 0; i < 2; i++) {
			addLocalParticle(ParticleTypes.FIREWORK, bottom, exhaust.add(exhaustSpread(0.025)));
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setIgnited(tag.getBoolean(IGNITED_TAG));
		setFuseTicks(tag.getInt(FUSE_TICKS_TAG));
		setFlightTicks(tag.getInt(FLIGHT_TICKS_TAG));
		ownerUuid = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;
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
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		registerPyroControllers(controllers);
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return animatableCache;
	}
}
