package top.ctnstudio.yearecho.world.entity.firework;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.entity.PropInteractionUtil;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.util.UUID;

public class LargeFireworkTubeEntity extends FireworkCarrierEntity implements GeoEntity {
	public static final int DEFAULT_FUSE_TICKS = 20;
	private static final double RENDER_DISTANCE_SQR = 16384.0;
	private static final String IGNITED_TAG = "Ignited";
	private static final String FUSE_TICKS_TAG = "FuseTicks";
	private static final String FLIGHT_TICKS_TAG = "FlightTicks";
	private static final String OWNER_TAG = "Owner";
	private static final EntityDataAccessor<Boolean> IGNITED = SynchedEntityData.defineId(
			LargeFireworkTubeEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> FUSE_TICKS = SynchedEntityData.defineId(
			LargeFireworkTubeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FLIGHT_TICKS = SynchedEntityData.defineId(
			LargeFireworkTubeEntity.class, EntityDataSerializers.INT);
	private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
	@Nullable
	private UUID ownerUuid;

	public LargeFireworkTubeEntity(EntityType<? extends LargeFireworkTubeEntity> type, Level level) {
		super(type, level);
	}

	public boolean isIgnited() {
		return entityData.get(IGNITED);
	}

	@Override
	protected void clearBurningFuse() {
		entityData.set(IGNITED, false);
		setFuseTicks(0);
		ownerUuid = null;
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

	public void ignite(@Nullable UUID owner) {
		if (isSpentTube()) {
			return;
		}
		freezePhysicsRotation();
		this.ownerUuid = owner;
		entityData.set(IGNITED, true);
		resetFuseExposure();
		PyroProgress.entityLit(this, owner);
		startFuse(DEFAULT_FUSE_TICKS);
		setFlightTicks(0);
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

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(IGNITED, false);
		builder.define(FUSE_TICKS, 0);
		builder.define(FLIGHT_TICKS, 0);
	}

	@Override
	protected boolean shouldSimulatePhysics() {
		return !mounted() && !isIgnited();
	}

	@Override
	public boolean isPickable() {
		return super.isPickable();
	}

	@Override
	public boolean participatesInObbContact() {
		return shouldSimulatePhysics() && super.participatesInObbContact();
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
		InteractionResult waxing = tryInteractWaxing(player, hand);
		if (waxing.consumesAction()) {
			return waxing;
		}
		ItemStack stack = player.getItemInHand(hand);
		if (FuseIgnitionUtil.isIgniter(stack)) {
			if (isSpentTube()) {
				return InteractionResult.PASS;
			}
			if (isIgnited()) {
				return InteractionResult.PASS;
			}
			if (level() instanceof ServerLevel server) {
				ignite(player.getUUID());
				FuseIgnitionUtil.consumeIgniter(player, hand, stack);
				YearEchoSounds.ignite(server, this);
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		if (!isIgnited() && PropInteractionUtil.hasPendingOffhandIgnition(player, hand)) {
			return InteractionResult.PASS;
		}
		if (!isIgnited() && getPassengers().isEmpty() && PropInteractionUtil.hasEmptyInteractionHand(player, hand)) {
			return PropInteractionUtil.recover(this, player, hand, recoveryStack(),
					SoundEvents.BAMBOO_BREAK, 0.8F, 0.9F);
		}
		return InteractionResult.PASS;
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
		if (!isIgnited() && !isAirborne() && getPassengers().isEmpty()) {
			PropInteractionUtil.breakByPlayer(this, player, recoveryStack(),
					SoundEvents.BAMBOO_BREAK, 0.8F, 0.9F);
		}
		return true;
	}

	@Override
	protected void afterPhysicsTick() {
		super.afterPhysicsTick();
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
	}

	public void detonateNow(ServerLevel server, @Nullable UUID owner) {
		if (isRemoved()) {
			return;
		}
		if (!isIgnited()) {
			ignite(owner);
		}
		setFuseTicks(0);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		entityData.set(IGNITED, tag.getBoolean(IGNITED_TAG));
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
