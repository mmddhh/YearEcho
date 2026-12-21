package top.ctnstudio.yearecho.common.entity.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.common.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.common.entity.physics.BodyMass;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainTool;
import top.ctnstudio.yearecho.events.BasinHeadLandingEvents;
import top.ctnstudio.yearecho.events.BasinProgressEvents;
import top.ctnstudio.yearecho.events.EntityGlueTickEvents;
import top.ctnstudio.yearecho.events.EntityMotionEvents;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.OrientedBox;
import top.ctnstudio.yearecho.util.entity.BasinHeadLandingUtil;
import top.ctnstudio.yearecho.util.entity.PropInteractionUtil;
import top.ctnstudio.yearecho.util.entity.TntBasinContact;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@SuppressWarnings("deprecation")
public class FlyingBasinEntity extends PhysicsPropEntity implements GeoEntity {
	public static final String BUCKET_NAME_KEY = "entity.yearecho.flying_basin.bucket";
	private static final double PLAYER_STRIKE_SPEED = 0.55;
	private static final double PLAYER_STRIKE_SPIN_FACTOR = 0.30;
	private static final float FALL_HEAD_CHANCE = 0.45F;
	private static final double IMPACT_SPEED_SQR_THRESHOLD = 0.08;
	private static final double DAMAGING_IMPACT_SPEED = 0.60;
	private static final double IMPACT_CONTACT_PROBE = 0.001;
	private static final double CLANG_APPROACH_SPEED = 0.22;
	private static final double CLANG_CONTACT_MARGIN = 0.04;
	private static final double REPEATED_CLANG_RANGE_SQR = 0.125 * 0.125;
	private static final double RESTING_SPEED_SQR = 1.0E-4;
	private static final double BLOCK_SUPPORT_PROBE = 0.05;
	private static final long IMPACT_HIT_COOLDOWN_TICKS = 10L;
	private static final long LAUNCHER_GRACE_TICKS = 6L;
	private static final String IS_BUCKET_TAG = "IsBucket";
	private static final String LAST_LAUNCHER_TAG = "LastLauncher";
	private static final String TRIED_HEAD_TARGETS_TAG = "TriedHeadTargets";
	private static final String TNT_SUPPORT_TAG = "TntSupport";
	private static final String TNT_SUPPORT_OFFSET_TAG = "TntSupportOffset";
	private static final int TNT_RESTORE_GRACE_TICKS = 2;
	private static final double TNT_CONTACT_TOLERANCE = 0.06;
	private static final double TNT_POSITION_EPSILON_SQR = 1.0E-8;
	private static final EntityDataAccessor<Integer> VESSEL = SynchedEntityData.defineId(FlyingBasinEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<CompoundTag> CARGO = SynchedEntityData.defineId(FlyingBasinEntity.class, EntityDataSerializers.COMPOUND_TAG);
	public GrainSnapshot cargo() { return GrainSnapshot.load(entityData.get(CARGO), true); }
	public void cargo(GrainSnapshot snapshot) { entityData.set(CARGO, snapshot.save()); }
	public int vesselId() { return entityData.get(VESSEL); }
	public void vesselId(int id) { entityData.set(VESSEL, id); }

	private static final EntityDataAccessor<Boolean> IS_BUCKET = SynchedEntityData.defineId(
			FlyingBasinEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Optional<UUID>> TNT_SUPPORT = SynchedEntityData.defineId(
			FlyingBasinEntity.class, EntityDataSerializers.OPTIONAL_UUID);
	private final AnimatableInstanceCache animatableCache = GeckoLibUtil.createInstanceCache(this);
	private final Set<UUID> triedHeadTargets = new HashSet<>();
	private final Map<UUID, Long> recentImpactHits = new HashMap<>();
	private final Set<UUID> soundingContacts = new HashSet<>();
	@Nullable
	private UUID lastLauncher;
	private long lastLaunchTick = -10L;
	@Nullable
	private BasinProgressEvents.Flight progressFlight;
	private long releaseTick = Long.MIN_VALUE;
	private boolean releasingForBlast;
	private @Nullable UUID tntSupport;
	private @Nullable Vec3 lastTntTop;
	private int tntRestoreGrace;
	private boolean soundedWallContact;
	private @Nullable Vec3 lastContactClangPosition;
	private long lastContactClangTick;

	public FlyingBasinEntity(EntityType<? extends FlyingBasinEntity> type, Level level) {
		super(type, level);
	}

	public static Vec3 tntTopPosition(PrimedTnt tnt) {
		return new Vec3(tnt.getX(), tnt.getBoundingBox().maxY, tnt.getZ());
	}

	public static boolean hasTntBasin(Level level, PrimedTnt tnt) {
		return tnt.getPassengers().stream().anyMatch(FlyingBasinEntity.class::isInstance)
				|| !supportedBasins(level, tnt).isEmpty();
	}

	public static void updateTntBasins(ServerLevel server, PrimedTnt tnt) {
		for (FlyingBasinEntity basin : supportedBasins(server, tnt)) {
			basin.followTnt(server, tnt);
		}
	}

	private static List<FlyingBasinEntity> supportedBasins(Level level, PrimedTnt tnt) {
		AABB search = new AABB(new Vec3(tnt.xo, tnt.yo, tnt.zo), tnt.position()).inflate(1.5);
		return level.getEntitiesOfClass(FlyingBasinEntity.class, search,
				basin -> basin.isAlive() && basin.entityData.get(TNT_SUPPORT).filter(tnt.getUUID()::equals).isPresent());
	}

	private static Vec3 impactContactDirection(
			OrientedBox start, OrientedBox end,
			OrientedBox targetStart, OrientedBox targetEnd,
			Vec3 targetMovement) {
		double hit = start.sweep(end, targetStart, targetEnd);
		if (!Double.isFinite(hit)) {
			return Vec3.ZERO;
		}

		Vec3 relativeMovement = end.center().subtract(start.center()).subtract(targetMovement);
		Vec3 atImpact = relativeMovement.scale(hit);
		Vec3 probe = atImpact.add(relativeMovement.normalize().scale(IMPACT_CONTACT_PROBE));
		Vec3 separation = start.move(probe).minimumTranslationVector(targetStart);
		if (separation != null) {
			return separation.normalize().scale(-1.0);
		}
		return targetStart.center().subtract(start.center()).subtract(atImpact).normalize();
	}

	public boolean isBucket() {
		return entityData.get(IS_BUCKET);
	}

	public void setBucket(boolean bucket) {
		entityData.set(IS_BUCKET, bucket);
	}

	@Override
	protected @NotNull Component getTypeName() {
		return isBucket() ? Component.translatable(BUCKET_NAME_KEY) : super.getTypeName();
	}

	@Override
	public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (IS_BUCKET.equals(accessor)) {
			refreshContactBoundingBox();
		}
	}

	public boolean isFireworkCarried() {
		return topSupport() instanceof FireworkCarrierEntity || getVehicle() instanceof FireworkCarrierEntity;
	}

	public boolean wasReleasedThisTick() {
		return level() instanceof ServerLevel server && releaseTick == server.getGameTime();
	}

	@Override
	protected boolean skipsFreePropPhysics() {
		return getVehicle() instanceof FireworkCarrierEntity
				|| tntSupport != null
				|| getVehicle() instanceof PrimedTnt
				|| wasReleasedThisTick();
	}

	public boolean needsMotionSampling() {
		if (isPhysicsSleeping()
				|| !isAlive()
				|| !shouldSimulatePhysics()
				|| skipsFreePropPhysics()) {
			return false;
		}
		return isAirborne()
				|| getDeltaMovement().lengthSqr() >= RESTING_SPEED_SQR
				|| !level().getBlockCollisions(this, getBoundingBox().move(0.0, -BLOCK_SUPPORT_PROBE, 0.0)).iterator().hasNext();
	}

	@Override
	public boolean participatesInObbContact() {
		return !(getVehicle() instanceof FireworkCarrierEntity) && super.participatesInObbContact();
	}

	@Override
	public boolean isPushable() {
		return !(getVehicle() instanceof FireworkCarrierEntity)
				&& !(getVehicle() instanceof PrimedTnt)
				&& super.isPushable();
	}

	@Override
	public @NotNull Vec3 getVehicleAttachmentPoint(@NotNull Entity vehicle) {
		if (vehicle instanceof PrimedTnt legacy) {
			return legacy.getPassengerRidingPosition(this).subtract(tntTopPosition(legacy));
		}
		return super.getVehicleAttachmentPoint(vehicle);
	}

	@Override
	public void removeVehicle() {
		Entity vehicle = getVehicle();
		super.removeVehicle();
		if (vehicle instanceof PrimedTnt tnt && tnt.isRemoved() && getVehicle() != tnt && !isRemoved()
				&& level() instanceof ServerLevel server && tnt.level() == server
				&& tnt.getRemovalReason() != RemovalReason.UNLOADED_TO_CHUNK
				&& server.hasChunkAt(tnt.blockPosition())) {
			Vec3 top = tntTopPosition(tnt);
			setPos(top.x, top.y, top.z);
			inheritFireworkVelocity(tnt.getDeltaMovement());
		}
	}

	public boolean trySupportOnTnt(ServerLevel server, PrimedTnt tnt) {
		if (isRemoved() || isPassenger() || level() != server || tnt.level() != server || !tnt.isAlive()
				|| hasTntBasin(server, tnt)) {
			return false;
		}
		setTntSupport(tnt.getUUID());
		lastTntTop = tntTopPosition(tnt);
		tntRestoreGrace = 0;
		setDeltaMovement(Vec3.ZERO);
		setAirborne(false);
		return true;
	}

	private void refreshTntSupport(ServerLevel server) {
		if (getVehicle() instanceof PrimedTnt legacy && legacy.isAlive()) {
			stopRiding();
			if (getVehicle() == null && trySupportOnTnt(server, legacy)) {
				Vec3 top = tntTopPosition(legacy);
				if (server.hasChunkAt(BlockPos.containing(top))) {
					setPos(top.x, top.y, top.z);
				}
			}
		}
		if (tntSupport == null) {
			return;
		}
		if (server.getEntity(tntSupport) instanceof PrimedTnt tnt && tnt.isAlive()) {
			if (lastTntTop == null) {
				lastTntTop = tntTopPosition(tnt);
				tntRestoreGrace = 0;
			}
			if (!canFollowTnt(tnt)) {
				clearTntSupport();
			}
		} else if (tntRestoreGrace > 0) {
			tntRestoreGrace--;
		} else {
			clearTntSupport();
		}
	}

	public boolean isSupportedByTnt(PrimedTnt tnt) {
		if (level().isClientSide) {
			return entityData.get(TNT_SUPPORT).filter(tnt.getUUID()::equals).isPresent()
					&& TntBasinContact.overlapsTopFootprint(EntityContactBoxes.at(this), tnt.getBoundingBox());
		}
		return tnt.getUUID().equals(tntSupport) && canFollowTnt(tnt);
	}

	private boolean canFollowTnt(PrimedTnt tnt) {
		if (lastTntTop == null || getDeltaMovement().lengthSqr() >= RESTING_SPEED_SQR || isPassenger()) {
			return false;
		}
		Vec3 top = tntTopPosition(tnt);
		Vec3 priorTop = new Vec3(tnt.xo, tnt.yo + tnt.getBbHeight(), tnt.zo);
		if (top.distanceToSqr(lastTntTop) > TNT_POSITION_EPSILON_SQR
				&& priorTop.distanceToSqr(lastTntTop) > TNT_POSITION_EPSILON_SQR) {
			return false;
		}
		OrientedBox support = OrientedBox.fromAabb(tnt.getBoundingBox().move(lastTntTop.subtract(top)));
		OrientedBox basin = EntityContactBoxes.at(this);
		OrientedBox bottom = BasinHeadLandingUtil.faceLayer(basin, false);
		return Math.abs(bottom.bounds().minY - lastTntTop.y) <= TNT_CONTACT_TOLERANCE
				&& BasinHeadLandingUtil.riderZone(support, 0.0, TNT_CONTACT_TOLERANCE).intersects(bottom)
				&& TntBasinContact.overlapsTopFootprint(basin, tnt.getBoundingBox());
	}

	private void followTnt(ServerLevel server, PrimedTnt tnt) {
		if (lastTntTop == null) {
			lastTntTop = BasinHeadLandingUtil.bottomCenter(EntityContactBoxes.at(this));
		}
		if (!canFollowTnt(tnt)) {
			clearTntSupport();
			return;
		}
		Vec3 top = tntTopPosition(tnt);
		Vec3 delta = top.subtract(lastTntTop);
		Vec3 intended = position().add(delta);
		if (!server.hasChunkAt(BlockPos.containing(intended))) {
			clearTntSupport();
			return;
		}
		if (delta.lengthSqr() > TNT_POSITION_EPSILON_SQR) {
			move(MoverType.SELF, delta);
			if (position().distanceToSqr(intended) > TNT_POSITION_EPSILON_SQR) {
				clearTntSupport();
				return;
			}
		}
		lastTntTop = top;
		if (tnt.isRemoved()) {
			clearTntSupport();
			inheritFireworkVelocity(tnt.getDeltaMovement());
		}
	}

	private void clearTntSupport() {
		setTntSupport(null);
		lastTntTop = null;
		tntRestoreGrace = 0;
	}

	private void setTntSupport(@Nullable UUID support) {
		tntSupport = support;
		entityData.set(TNT_SUPPORT, Optional.ofNullable(support));
	}

	public void onFireworkReleased(Vec3 velocity) {
		releaseTick = level().getGameTime();
		if (!releasingForBlast) {
			inheritFireworkVelocity(velocity);
		}
	}

	public void releaseFromFireworkBlast(BlastField field, @Nullable ServerPlayer launcher) {
		Entity support = topSupport() == null ? getVehicle() : topSupport();
		if (!(support instanceof FireworkCarrierEntity carrier)) {
			return;
		}
		Vec3 velocity = carrier.getDeltaMovement();
		if (hasTopSupport(carrier)) {
			setTopSupport(null);
			releaseTick = level().getGameTime();
			if (!tryLaunchFromBlast(field, launcher, carrier)) {
				inheritFireworkVelocity(velocity);
			}
			return;
		}
		releasingForBlast = true;
		try {
			stopRiding();
		} finally {
			releasingForBlast = false;
		}
		if (!isFireworkCarried() && !tryLaunchFromBlast(field, launcher, carrier)) {
			inheritFireworkVelocity(velocity);
		}
	}

	private void inheritFireworkVelocity(Vec3 velocity) {
		setDeltaMovement(velocity);
		setOnGround(false);
		setAirborne(true);
		hasImpulse = true;
		hurtMarked = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(IS_BUCKET, false);
		builder.define(VESSEL, 0);
		builder.define(CARGO, new CompoundTag());
		builder.define(TNT_SUPPORT, Optional.empty());
	}

	@Override
	protected double getBounceRestitution() {
		return 0.21;
	}

	@Override
	protected TagKey<Fluid> floatingFluid() {
		return FluidTags.LAVA;
	}

	@Override
	protected double getFloatingWaveOffset() {
		return Math.sin(tickCount * 0.14 + getId()) * 0.045;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		return source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypes.LAVA) || super.isInvulnerableTo(source);
	}

	@Override
	public boolean ignoreExplosion(@NotNull Explosion explosion) {
		return true;
	}

	public void launchFromBlast(Vec3 blastPos, @Nullable ServerPlayer launcher) {
		launchFromBlast(blastPos, launcher, 1.5F);
	}

	public void launchFromBlast(Vec3 blastPos, @Nullable ServerPlayer launcher, float power) {
		launchFromBlast(new BlastField(level(), blastPos, power, 1.0F), launcher);
	}

	public void launchFromBlast(BlastField field, @Nullable ServerPlayer launcher) {
		if (getVehicle() instanceof PrimedTnt tnt) {
			stopRiding();
			if (getVehicle() == tnt) {
				return;
			}
		}
		if (!(getVehicle() instanceof FireworkCarrierEntity) && !wasReleasedThisTick()) {
			clearTntSupport();
			tryLaunchFromBlast(field, launcher, null);
		}
	}

	private boolean tryLaunchFromBlast(BlastField field, @Nullable ServerPlayer launcher,
	                                   @Nullable FireworkCarrierEntity formerCarrier) {
		if (!applyBlastImpulse(field, 1.0F, 1.0F)) return false;
		lastLaunchTick = level().getGameTime();
		triedHeadTargets.clear();
		recentImpactHits.clear();
		lastLauncher = launcher != null ? launcher.getUUID() : null;
		progressFlight = BasinProgressEvents.launched(this, field, lastLauncher);

		if (level() instanceof ServerLevel server) {
			EntityMotionEvents.activate(server);
			server.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND,
					SoundSource.BLOCKS, 0.9F, 1.3F);

			launchRidersOnTop(server, getDeltaMovement(), formerCarrier);
		}
		return true;
	}

	private void launchRidersOnTop(ServerLevel server, Vec3 launchVel, @Nullable FireworkCarrierEntity formerCarrier) {
		OrientedBox riderZone = BasinHeadLandingUtil.riderZone(EntityContactBoxes.at(this), 0.2, 0.65);
		List<Entity> riders = server.getEntities(this, riderZone.bounds().inflate(EntityContactBoxes.BROAD_PHASE_MARGIN),
				entity -> entity.isAlive() && !entity.isSpectator() && !isGluedTo(entity)
						&& (formerCarrier == null || !entity.isPassengerOfSameVehicle(formerCarrier))
						&& BasinHeadLandingUtil.standsAbove(riderZone, EntityContactBoxes.at(entity)));
		double riderY = launchVel.y;
		for (Entity rider : riders) {
			if (progressFlight != null && rider instanceof ServerPlayer player) progressFlight.rider(this, player);
			rider.setDeltaMovement(launchVel.x * 0.85, riderY, launchVel.z * 0.85);
			rider.setOnGround(false);
			rider.hurtMarked = true;
		}
	}

	@Override
	protected void onPhysicsImpact(Vec3 oldVel, Vec3 newVel, boolean hitGround, boolean hitWall) {
		if (hitGround) {
			playBounceClang(0.45F, 1.45F);
			playGroundBlockFeedback(oldVel);
		} else if (hitWall && !soundedWallContact && oldVel.subtract(newVel).length() >= CLANG_APPROACH_SPEED
				&& hasBlockContactInDirection(oldVel)) {
			soundedWallContact = true;
			playBounceClang(0.45F, 1.45F);
		}
	}

	private void playGroundBlockFeedback(Vec3 oldVel) {
		BlockPos belowPos = BlockPos.containing(getX(), getY() - 0.08, getZ());
		BlockState state = level().getBlockState(belowPos);
		if (state.isAir()) {
			belowPos = getBlockPosBelowThatAffectsMyMovement();
			state = level().getBlockState(belowPos);
		}
		if (state.isAir()) {
			return;
		}
		SoundType soundType = state.getSoundType(level(), belowPos, this);
		float volume = Math.min(0.85F, soundType.getVolume() * 0.65F);
		level().playSound(null, getX(), getY(), getZ(), soundType.getStepSound(),
				SoundSource.BLOCKS, volume, soundType.getPitch());
		if (level() instanceof ServerLevel serverLevel) {
			double impactSpeed = Math.abs(oldVel.y);
			int count = Mth.clamp((int) Math.round(6.0 + impactSpeed * 12.0), 6, 16);
			serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
					getX(), getY() + 0.04, getZ(), count, 0.28, 0.04, 0.28, 0.08);
		}
	}

	private boolean hasBlockContactInDirection(Vec3 velocity) {
		Vec3 probe = velocity.normalize().scale(CLANG_CONTACT_MARGIN);
		return level().getBlockCollisions(this, getBoundingBox().move(probe)).iterator().hasNext();
	}

	@Override
	public void tick() {
		Level startLevel = level();
		if (startLevel instanceof ServerLevel server) {
			soundingContacts.removeIf(id -> !(server.getEntity(id) instanceof LivingEntity living)
					|| !living.isAlive() || !EntityContactBoxes.at(this).intersects(EntityContactBoxes.at(living)));
			refreshTntSupport(server);
			if (progressFlight != null && (!isAirborne() || onGround() || isFireworkCarried() || tntSupport != null)) {
				progressFlight = null;
			}
			if (needsMotionSampling()) {
				EntityMotionEvents.activate(server);
			}
		}
		Vec3 startPosition = position();
		Vec3 startVelocity = getDeltaMovement();
		boolean wasFlying = isAirborne() && !onGround();
		OrientedBox start = startLevel instanceof ServerLevel && !skipsFreePropPhysics() && shouldSimulatePhysics()
				? EntityContactBoxes.at(this) : null;
		super.tick();
		if (startLevel instanceof ServerLevel server
				&& start != null
				&& EntityGlueTickEvents.afterMotion(server, this,
				() -> finishMotion(startLevel, startPosition, startVelocity, wasFlying, start))) {
			return;
		}
		finishMotion(startLevel, startPosition, startVelocity, wasFlying, start);
	}

	@Override
	protected void runFreeMotionAfterWake() {
		Level startLevel = level();
		Vec3 startPosition = position();
		Vec3 startVelocity = getDeltaMovement();
		boolean wasFlying = isAirborne() && !onGround();
		OrientedBox start = EntityContactBoxes.at(this);
		super.runFreeMotionAfterWake();
		finishMotion(startLevel, startPosition, startVelocity, wasFlying, start);
	}

	private void finishMotion(
			Level startLevel,
			Vec3 startPosition,
			Vec3 startVelocity,
			boolean wasFlying,
			@Nullable OrientedBox start) {
		if (!horizontalCollision && !verticalCollision) {
			soundedWallContact = false;
		}
		if (!(level() instanceof ServerLevel server)
				|| startLevel != server
				|| start == null
				|| isRemoved()
				|| skipsFreePropPhysics()
				|| BasinHeadLandingEvents.isContinuous(this, startPosition)) {
			return;
		}

		if (progressFlight != null) progressFlight.checkHeight(server, getY());
		Vec3 endVelocity = getDeltaMovement();
		Vec3 impactVelocity = wasFlying && startVelocity.lengthSqr() > endVelocity.lengthSqr() ? startVelocity : endVelocity;
		boolean impact = (wasFlying || (isAirborne() && !onGround())) && impactVelocity.lengthSqr() > IMPACT_SPEED_SQR_THRESHOLD;
		OrientedBox end = EntityContactBoxes.at(this);
		if (!impact && end.center().y >= start.center().y) {
			return;
		}
		Vec3 endPosition = position();
		Vec3 movement = endPosition.subtract(startPosition);
		long launchTick = lastLaunchTick;
		if (BasinHeadLandingEvents.queue(server, start, end, impact, (heads, impacts) -> {
			if (isRemoved()
					|| level() != server
					|| !position().equals(endPosition)
					|| skipsFreePropPhysics()
					|| launchTick != lastLaunchTick) {
				return;
			}
			if (!tryEquipHead(server, heads)) {
				handleFlyingImpacts(server, start, end, movement, impactVelocity, impacts);
			}
		})) {
			return;
		}

		if (impact) {
			handleFlyingImpacts(server,
					start, end,
					movement,
					impactVelocity,
					server.getEntitiesOfClass(LivingEntity.class, end.bounds(),
							entity -> entity.isAlive() && !entity.isSpectator() && end.intersects(EntityContactBoxes.at(entity))));
		}
	}

	private void playBounceClang(float volume, float pitch) {
		playContactClang(volume, pitch, false);
	}

	private void playContactClang(float volume, float pitch, boolean playerStrike) {
		if (level() instanceof ServerLevel server) {
			Vec3 position = position();
			long tick = server.getGameTime();
			if (!playerStrike && lastContactClangPosition != null && tick - lastContactClangTick <= 1L
					&& position.distanceToSqr(lastContactClangPosition) <= REPEATED_CLANG_RANGE_SQR) {
				return;
			}
			lastContactClangPosition = position;
			lastContactClangTick = tick;
			server.playSound(null, position.x, position.y, position.z, SoundEvents.ANVIL_LAND,
					SoundSource.BLOCKS, volume, pitch);
		}
	}

	private boolean tryEquipHead(ServerLevel server, List<ServerPlayer> candidates) {
		for (ServerPlayer target : candidates) {
			if (target.level() == server && target.isAlive() && !target.isSpectator()
					&& target.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
					&& triedHeadTargets.add(target.getUUID()) && random.nextFloat() < FALL_HEAD_CHANCE) {
				equipOntoHead(server, target);
				return true;
			}
		}

		return false;
	}

	private void handleFlyingImpacts(
			ServerLevel server,
			OrientedBox start, OrientedBox end,
			Vec3 movement,
			Vec3 vel,
			List<LivingEntity> targets) {
		if (targets.isEmpty()) {
			return;
		}

		long now = server.getGameTime();
		double speed = vel.length();
		float damage = Mth.lerp(Mth.clamp((float) ((speed - 0.28) / 0.92), 0.0F, 1.0F), 2.0F, 4.0F);
		for (LivingEntity target : targets) {
			if (target.level() != server || !target.isAlive() || target.isSpectator()) {
				continue;
			}
			if (lastLauncher != null && lastLauncher.equals(target.getUUID())
					&& now - lastLaunchTick < LAUNCHER_GRACE_TICKS) {
				continue;
			}
			OrientedBox targetEnd = EntityContactBoxes.at(target);
			OrientedBox sampledStart = BasinHeadLandingEvents.startBox(server, target, targetEnd);
			OrientedBox targetStart = sampledStart == null ? targetEnd : sampledStart;
			Vec3 targetMovement = targetEnd.center().subtract(targetStart.center());
			Vec3 contactDirection = impactContactDirection(start, end, targetStart, targetEnd, targetMovement);
			if (vel.subtract(target.getDeltaMovement()).dot(contactDirection) >= CLANG_APPROACH_SPEED
					&& soundingContacts.add(target.getUUID())) {
				playBounceClang(0.55F, 1.55F);
			}
			if (isGluedTo(target)
					|| speed < DAMAGING_IMPACT_SPEED
					|| movement.subtract(targetMovement).dot(contactDirection) < DAMAGING_IMPACT_SPEED) {
				continue;
			}
			Long lastHit = recentImpactHits.get(target.getUUID());
			if (lastHit != null && now - lastHit < IMPACT_HIT_COOLDOWN_TICKS) {
				continue;
			}
			recentImpactHits.put(target.getUUID(), now);
			float before = target.getHealth() + target.getAbsorptionAmount();
			target.hurt(damageSources().flyIntoWall(), damage);
			if (progressFlight != null && target.getHealth() + target.getAbsorptionAmount() < before) {
				progressFlight.damaged(server, target, isBucket());
			}
			target.push(vel.x * 0.35, 0.18, vel.z * 0.35);
			target.hurtMarked = true;
		}
	}

	private void equipOntoHead(ServerLevel server, ServerPlayer target) {
		ItemStack helmet = isBucket() ? new ItemStack(Items.BUCKET) : new ItemStack(YearEchoItems.IRON_BASIN.get());
		if (!isBucket()) {
			GrainTool.identify(helmet, vesselId());
			cargo().write(helmet);
		}
		target.setItemSlot(EquipmentSlot.HEAD, helmet);
		server.playSound(null, target.getX(), target.getY() + target.getEyeHeight(), target.getZ(),
				SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.7F, 1.6F);

		YearEchoCriteriaTriggers.BASIN_HEAD.get().trigger(target);
		if (lastLauncher != null && !lastLauncher.equals(target.getUUID())) {
			Entity launcherEntity = server.getEntity(lastLauncher);
			if (launcherEntity instanceof ServerPlayer launcherPlayer) {
				YearEchoCriteriaTriggers.BASIN_HEAD.get().trigger(launcherPlayer);
			}
		}

		discard();
	}

	@Override
	public ItemStack getPickedResult(@NotNull HitResult target) {
		return new ItemStack(isBucket() ? Items.BUCKET : YearEchoItems.IRON_BASIN.get());
	}

	@Override
	public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
		if (!isBucket() && !isRemoved() && !player.isSpectator() && PropInteractionUtil.hasEmptyInteractionHand(player, hand)) {
			if (level() instanceof ServerLevel server) {
				var basin = new ItemStack(YearEchoItems.IRON_BASIN.get());
				GrainTool.identify(basin, vesselId());
				cargo().write(basin);
				player.setItemInHand(hand, basin);
				discard();
				server.playSound(null, blockPosition(), SoundEvents.LANTERN_BREAK, SoundSource.BLOCKS, .7f, 1.1f);
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		if (!isBucket()) return InteractionResult.PASS;
		ItemStack item = new ItemStack(Items.BUCKET);
		return PropInteractionUtil.recover(this, player, hand, item, SoundEvents.LANTERN_BREAK, 0.7F, 1.1F);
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

		if (level() instanceof ServerLevel server
				&& isAlive()
				&& !player.isSpectator()
				&& !isInvulnerableTo(server.damageSources().playerAttack(player))) {
			strikeFrom(player);
		}
		return true;
	}

	private void strikeFrom(Player player) {
		Vec3 eye = player.getEyePosition();
		Vec3 view = player.getViewVector(1.0F);
		double reach = player.entityInteractionRange();
		HitResult blockHit = player.pick(reach, 1.0F, false);
		Vec3 end = blockHit.getType() == HitResult.Type.MISS ? eye.add(view.scale(reach)) : blockHit.getLocation();
		Optional<EntityContactBoxes.ContactRayHit> contact = EntityContactBoxes.clip(this, eye, end);
		if (contact.isEmpty()) {
			return;
		}

		EntityContactBoxes.ContactRayHit hit = contact.get();
		AABB search = player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(EntityContactBoxes.BROAD_PHASE_MARGIN);
		EntityHitResult nearer = ProjectileUtil.getEntityHitResult(player, eye, hit.position(), search,
				entity -> entity != this && entity.isPickable() && !entity.isSpectator(),
				eye.distanceToSqr(hit.position()));
		if (nearer != null) {
			return;
		}

		Vec3 strikeVelocity = view.scale(PLAYER_STRIKE_SPEED);
		Vec3 angularDelta = strikeAngularVelocityDegrees(hit.position(), strikeVelocity);
		stopRiding();
		if (isPassenger()) {
			return;
		}

		setTopSupport(null);
		clearTntSupport();
		progressFlight = null;
		inheritFireworkVelocity(strikeVelocity);
		setAngularVelocity(getAngVelX() + (float) angularDelta.x, getAngVelY() + (float) angularDelta.y,
				getAngVelZ() + (float) angularDelta.z);
		playContactClang(0.7F, 1.1F, true);
	}

	private Vec3 strikeAngularVelocityDegrees(Vec3 hitPosition, Vec3 strikeVelocity) {
		OrientedBox body = EntityContactBoxes.at(this);
		BodyMass mass = new BodyMass(body);
		Vec3 impulse = strikeVelocity.scale(PLAYER_STRIKE_SPIN_FACTOR / mass.inverseMass);
		Vec3 torque = hitPosition.subtract(mass.center).cross(impulse);
		return mass.angularResponse(body, torque).scale(180.0 / Math.PI);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setBucket(tag.getBoolean(IS_BUCKET_TAG));
		vesselId(tag.getInt("VesselId"));
		cargo(GrainSnapshot.load(tag.getCompound("BasinLoad"), true));
		if (tag.getBoolean("Inverted")) {
			setPhysicsRotation(getPhysicsRotation(1.0F).rotateZ((float) Math.PI));
		}
		lastLauncher = tag.hasUUID(LAST_LAUNCHER_TAG) ? tag.getUUID(LAST_LAUNCHER_TAG) : null;
		clearTntSupport();
		if (tag.hasUUID(TNT_SUPPORT_TAG)) {
			setTntSupport(tag.getUUID(TNT_SUPPORT_TAG));
			tntRestoreGrace = TNT_RESTORE_GRACE_TICKS;
			if (tag.contains(TNT_SUPPORT_OFFSET_TAG, Tag.TAG_COMPOUND)) {
				CompoundTag offset = tag.getCompound(TNT_SUPPORT_OFFSET_TAG);
				lastTntTop = position().add(offset.getDouble("X"), offset.getDouble("Y"), offset.getDouble("Z"));
			}
		}
		triedHeadTargets.clear();
		for (Tag entry : tag.getList(TRIED_HEAD_TARGETS_TAG, Tag.TAG_INT_ARRAY)) {
			//noinspection PatternVariableHidesField
			if (entry instanceof IntArrayTag uuid && uuid.size() == 4) {
				triedHeadTargets.add(NbtUtils.loadUUID(uuid));
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean(IS_BUCKET_TAG, isBucket());
		tag.putInt("VesselId", vesselId());
		if (!cargo().empty()) tag.put("BasinLoad", entityData.get(CARGO).copy());
		if (tntSupport != null) {
			tag.putUUID(TNT_SUPPORT_TAG, tntSupport);
			if (lastTntTop != null) {
				Vec3 offset = lastTntTop.subtract(position());
				CompoundTag savedOffset = new CompoundTag();
				savedOffset.putDouble("X", offset.x);
				savedOffset.putDouble("Y", offset.y);
				savedOffset.putDouble("Z", offset.z);
				tag.put(TNT_SUPPORT_OFFSET_TAG, savedOffset);
			}
		}
		if (lastLauncher != null) {
			tag.putUUID(LAST_LAUNCHER_TAG, lastLauncher);
		}
		if (!triedHeadTargets.isEmpty()) {
			ListTag targets = new ListTag();
			for (UUID target : triedHeadTargets) {
				targets.add(NbtUtils.createUUID(target));
			}
			tag.put(TRIED_HEAD_TARGETS_TAG, targets);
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
