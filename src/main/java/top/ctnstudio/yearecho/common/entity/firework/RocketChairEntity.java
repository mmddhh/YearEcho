package top.ctnstudio.yearecho.common.entity.firework;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.network.clientbound.RocketChairBloomPayload;
import top.ctnstudio.yearecho.network.serverbound.RocketChairInputPayload;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.firecracker.FuseExposure;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

public final class RocketChairEntity extends Entity implements PyroAnimatable {
	public static final double SEAT = 9.0 / 16;
	private static final EntityDataAccessor<Boolean> VARIANT = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> FUEL = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> HEAT = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> BOOST = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Vector3f> ATTITUDE = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.VECTOR3);
	public static final byte IDLE = 0, CHARGE = 1, CRUISE = 2, POWDER = 3, ROCKET = 4, OVERHEAT_SPIN = 5, OVERHEAT_FALL = 6;
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final RocketChairEngine<ItemStack> engine = new RocketChairEngine<>();
	private ItemStack memory = ItemStack.EMPTY;
	private boolean automatic, thrust, brake, launched;
	private int steer, inputTicks, charge;
	private float aimYaw, aimPitch, yawRate, pitchRate, roll, rollRate, kick, kickRate, tumble, tumbleRate;
	private Vector3f previous = new Vector3f(), current = new Vector3f();
	private int impactTicks, lerpSteps;
	private Vec3 targetPosition;
	private float targetYaw, targetPitch;

	public RocketChairEntity(EntityType<? extends RocketChairEntity> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(VARIANT, false).define(FUEL, 100F).define(HEAT, 0F).define(BOOST, 0F)
				.define(COLOR, -1).define(MODE, IDLE).define(ATTITUDE, new Vector3f());
	}

	public boolean bamboo() { return entityData.get(VARIANT); }
	public float fuel() { return entityData.get(FUEL); }
	public float heat() { return entityData.get(HEAT); }
	public float boost() { return entityData.get(BOOST); }
	public int color() { return entityData.get(COLOR); }
	public byte mode() { return entityData.get(MODE); }
	public float bank(float partial) { return Mth.rotLerp(partial, previous.x, current.x); }
	public float recoil(float partial) { return Mth.lerp(partial, previous.y, current.y); }
	public float tilt(float partial) { return getViewXRot(partial) - recoil(partial) + Mth.rotLerp(partial, previous.z, current.z); }
	public float impact() { return impactTicks / 8F; }

	@Override public boolean isPickable() { return isAlive(); }
	@Override public boolean isPyroActive() { return heat() > 50; }
	@Override public float remainingFuseTicks(float partial) { return Math.max(1, 100 - heat()); }
	@Override public float fuseRemainingRatio(float partial) { return 1 - heat() / 100; }
	@Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
	@Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

	@Override
	public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
		// Landing damage is based on impact velocity, including after a successful pull-up.
		return false;
	}

	@Override
	public Vec3 getPassengerRidingPosition(Entity passenger) {
		return position().add(0, SEAT, 0);
	}

	public boolean parked() {
		return onGround() && getDeltaMovement().lengthSqr() < 0.0025 && mode() == IDLE;
	}

	public void place(boolean bamboo, float fuel) {
		entityData.set(VARIANT, bamboo);
		engine.restore(fuel, 0, 0, false);
		entityData.set(FUEL, (float) engine.fuel());
	}

	public ItemStack recoveryStack() {
		var stack = new ItemStack(bamboo() ? YearEchoItems.BAMBOO_ROCKET_CHAIR.get() : YearEchoItems.OAK_ROCKET_CHAIR.get());
		stack.set(YearEchoDataComponents.ROCKET_CHAIR_FUEL.get(), fuel());
		return stack;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (!(source.getDirectEntity() instanceof Player) || isVehicle() || isRemoved()) return false;
		if (!level().isClientSide) {
			spawnAtLocation(recoveryStack());
			discard();
		}
		return true;
	}

	private boolean eligible(Mob mob) {
		return mob.isAlive() && !mob.isPassenger() && !mob.isVehicle() && !mob.getType().is(Tags.EntityTypes.BOSSES);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		var stack = player.getItemInHand(hand);
		if (FuseIgnitionUtil.isIgniter(stack)) {
			if (!launch()) return InteractionResult.FAIL;
			if (!level().isClientSide) FuseIgnitionUtil.consumeIgniter(player, hand, stack);
		} else if (isVehicle() || automatic) {
			return InteractionResult.PASS;
		} else if (isFuel(stack)) {
			if (fuel() >= 100) return InteractionResult.FAIL;
			if (level() instanceof ServerLevel level) {
				feed(stack, player, false);
				playSound(SoundEvents.BUNDLE_INSERT, 1, 1);
				level.sendParticles(ParticleTypes.CRIT, getX(), getY() + SEAT, getZ(), 10, 0.3, 0.2, 0.3, 0.06);
			}
		} else if (stack.isEmpty() && player.isShiftKeyDown()) {
			if (!level().isClientSide) {
				player.getInventory().placeItemBackInInventory(recoveryStack());
				discard();
			}
		} else if (!level().isClientSide) {
			for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(7), this::eligible)) {
				if (mob.getLeashHolder() == player && mob.startRiding(this)) {
					mob.dropLeash(true, true);
					return InteractionResult.CONSUME;
				}
			}
			if (!player.startRiding(this)) return InteractionResult.PASS;
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	public static boolean isFuel(ItemStack stack) {
		return stack.is(Items.GUNPOWDER) || stack.is(Items.FIREWORK_ROCKET);
	}

	public void feed(ItemStack stack, Player player, boolean riding) {
		if (stack.is(Items.GUNPOWDER)) {
			if (riding) engine.powder();
			else engine.refill(10);
		} else {
			var program = FireworkProgram.decode(ShowItems.data(stack));
			var fireworks = ShowItems.inherited(stack);
			int flight = program != null ? program.shot(0).flight() : fireworks == null ? 1 : Mth.clamp(fireworks.flightDuration(), 1, 3);
			boolean colored = program != null || fireworks != null && !fireworks.explosions().isEmpty();
			if (colored) {
				memory = new ItemStack(Items.FIREWORK_ROCKET);
				if (fireworks != null) memory.set(DataComponents.FIREWORKS, fireworks);
				if (program != null) ShowItems.apply(memory, program);
			}
			if (riding) engine.rocket(flight, colored ? memory : null);
			else engine.refill(10 * (1 + flight));
		}
		if (riding) {
			kickRate = stack.is(Items.GUNPOWDER) ? 8 : 13;
			playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.6F, 1.4F);
		}
		entityData.set(FUEL, (float) engine.fuel());
		stack.consume(1, player);
	}

	public boolean launch() {
		if (automatic || fuel() <= 0 || isInWater() || engine.locked() || getFirstPassenger() instanceof Player) return false;
		if (!level().isClientSide) {
			automatic = true;
			aimYaw = getYRot();
			aimPitch = -65;
		}
		return true;
	}

	public void control(RocketChairInputPayload input) {
		inputTicks = 6;
		thrust = input.thrust();
		brake = input.brake();
		steer = Mth.clamp(input.steer(), -1, 1);
		aimYaw = Mth.wrapDegrees(input.lookYaw());
		aimPitch = Mth.clamp(input.lookPitch(), -90, 90);
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		inputTicks = 0;
		charge = 0;
	}

	public boolean skimming() {
		return !isInWater() && (level().getFluidState(blockPosition().below()).is(FluidTags.WATER)
				|| level().getFluidState(blockPosition().below(2)).is(FluidTags.WATER));
	}

	private float cooling(ServerLevel level) {
		if (skimming()) return 2.2F;
		if (getY() > 192 || level.getBiome(blockPosition()).value().coldEnoughToSnow(blockPosition())) return 1.8F;
		return FuseExposure.exposure(level, position(), getBoundingBox()) > 0 ? 1.7F : 1;
	}

	@Override
	public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
		targetPosition = new Vec3(x, y, z);
		targetYaw = yaw;
		targetPitch = pitch;
		lerpSteps = 2;
	}

	@Override public double lerpTargetX() { return lerpSteps > 0 ? targetPosition.x : getX(); }
	@Override public double lerpTargetY() { return lerpSteps > 0 ? targetPosition.y : getY(); }
	@Override public double lerpTargetZ() { return lerpSteps > 0 ? targetPosition.z : getZ(); }
	@Override public float lerpTargetYRot() { return lerpSteps > 0 ? targetYaw : getYRot(); }
	@Override public float lerpTargetXRot() { return lerpSteps > 0 ? targetPitch : getXRot(); }

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			if (lerpSteps > 0) {
				lerpPositionAndRotationStep(lerpSteps--, targetPosition.x, targetPosition.y, targetPosition.z, targetYaw, targetPitch);
			}
			previous = current;
			current = entityData.get(ATTITUDE);
			if (impactTicks > 0) impactTicks--;
			return;
		}
		if (inputTicks > 0) inputTicks--;
		if (inputTicks == 0) {
			thrust = brake = false;
			steer = 0;
		}
		if (isInWater() || engine.fuel() <= 0) automatic = false;
		if (!isVehicle() && !automatic && parked() && tickCount % 5 == 0) {
			for (Mob mob : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(0.12), this::eligible)) {
				if (!mob.isLeashed() && mob.startRiding(this)) break;
			}
		}
		boolean requested = (automatic || thrust && !brake) && engine.fuel() > 0 && !isInWater() && !engine.locked();
		if (!requested || !onGround()) charge = 0;
		if (!requested) launched = false;
		boolean charging = requested && onGround() && !launched && (charge > 0 || getDeltaMovement().horizontalDistanceSqr() < 0.0025) && charge < 5;
		if (charging && ++charge == 1) playSound(SoundEvents.TNT_PRIMED, 0.6F, 1.8F);
		boolean takeoff = requested && !charging && charge == 5;
		if (takeoff) {
			launched = true;
			charge = 0;
			playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1, 1);
		}
		boolean powered = requested && !charging || engine.spin() > 0 && engine.fuel() > 0 && !isInWater();
		float environment = engine.heat() > 0 || powered ? cooling(level) : 1;
		if (engine.thermalTick(powered, automatic, bamboo(), level.dimension() == Level.NETHER, isInWater(), environment)) {
			blowout();
			powered = false;
		}
		rotate();
		fly(level, powered, takeoff);
		syncFlight(powered, charging);
		engine.advance(powered, item -> bloom(item, false));
		entityData.set(FUEL, (float) engine.fuel());
	}

	private byte flightMode(boolean powered, boolean charging) {
		if (engine.spin() > 0) return OVERHEAT_SPIN;
		if (engine.locked()) return OVERHEAT_FALL;
		if (charging) return CHARGE;
		if (!powered) return IDLE;
		if (engine.rocketBoost() > 0) return ROCKET;
		return engine.powderBoost() > 0 ? POWDER : CRUISE;
	}

	private void syncFlight(boolean powered, boolean charging) {
		entityData.set(MODE, flightMode(powered, charging));
		entityData.set(HEAT, engine.heat());
		entityData.set(BOOST, (float) (engine.powderBoost() + engine.rocketBoost()));
		entityData.set(ATTITUDE, new Vector3f(roll, kick, tumble));
		var star = engine.colorSource();
		int color = -1;
		if (star != null) {
			var stars = ShowItems.inherited(star).explosions();
			var colors = stars.get((tickCount / 4) % stars.size()).colors();
			if (!colors.isEmpty()) color = colors.getInt((tickCount / 2) % colors.size());
		}
		entityData.set(COLOR, color);
	}

	private void rotate() {
		if (engine.spin() > 0) {
			yawRate = 20;
			rollRate = 29;
			pitchRate = 0;
		} else if (engine.locked() && !onGround() && !isInWater()) {
			yawRate *= 0.95F;
			tumble += tumbleRate;
		} else {
			float response = bamboo() ? 1.18F : 1;
			boolean aiming = automatic || inputTicks > 0 && (!onGround() || thrust);
			float turn = aiming ? Mth.wrapDegrees(aimYaw + steer * 30 - getYRot()) : 0;
			yawRate = Mth.clamp(yawRate * 0.68F + turn * 0.065F * response, -14, 14);
			pitchRate = Mth.clamp(pitchRate * 0.66F + ((aiming ? aimPitch : 0) - getXRot()) * 0.075F * response, -11, 11);
			float bank = Mth.clamp(yawRate * 2.6F + steer * 20, -38, 38);
			rollRate = rollRate * 0.63F + Mth.wrapDegrees(bank - roll) * 0.14F * response;
			tumble = Mth.wrapDegrees(tumble) * 0.78F;
		}
		setYRot(Mth.wrapDegrees(getYRot() + yawRate));
		setXRot(Mth.clamp(getXRot() + pitchRate, -90, 90));
		roll = Mth.wrapDegrees(roll + rollRate);
		if (!engine.locked() && Math.abs(roll) < 65) roll = Mth.clamp(roll, -38, 38);
		kickRate = kickRate * 0.67F - kick * 0.18F;
		kick = Mth.clamp(kick + kickRate, -5, 20);
	}

	private void fly(ServerLevel level, boolean powered, boolean takeoff) {
		Vec3 motion = getDeltaMovement();
		if (isInWater()) {
			motion = motion.scale(0.8).add(0, 0.04, 0);
		} else if (powered) {
			double response = 0.12 * (bamboo() ? 1.18 : 1);
			Vec3 direction = Vec3.directionFromRotation(getXRot(), getYRot());
			motion = motion.scale(1 - response).add(direction.scale(engine.speed() * response));
			if (takeoff) motion = motion.add(0, 0.34, 0);
		} else {
			motion = motion.scale(brake && !engine.locked() ? 0.80 : onGround() ? 0.86 : 0.985).add(0, -0.055, 0);
		}
		setDeltaMovement(motion);
		move(MoverType.SELF, motion);
		Vec3 after = getDeltaMovement();
		if (verticalCollision) setDeltaMovement(after.x, 0, after.z);
		if (isInWater()) return;
		double wall = horizontalCollision ? motion.subtract(after).horizontalDistance() : 0;
		double impact = Math.max(wall, verticalCollision ? Math.abs(motion.y) : 0);
		if (onGround() && motion.y < -0.12) kickRate = 4;
		if (impact > 0.7) {
			setDeltaMovement(after.x * 0.7 - (motion.x - after.x) * 0.48, Math.min(0.42, impact * 0.28),
					after.z * 0.7 - (motion.z - after.z) * 0.48);
			level.broadcastEntityEvent(this, (byte) 61);
			playSound(SoundEvents.WOOD_BREAK, 1, 0.7F);
			if (isVehicle()) {
				getFirstPassenger().hurt(damageSources().flyIntoWall(), (float) ((impact - 0.55) * (bamboo() ? 5 : 4)));
			}
		}
		if (impact > 0.7 || onGround() && motion.horizontalDistance() > 0.28) {
			rollRate += random.nextFloat() * 12 - 6;
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.1, getZ(), 12, 0.4, 0.12, 0.4, 0.12);
		}
	}

	@Override
	public void handleEntityEvent(byte event) {
		if (event == 61) impactTicks = 8;
		else super.handleEntityEvent(event);
	}

	private void bloom(ItemStack star, boolean large) {
		Vec3 center = position().add(0, SEAT, 0);
		if (!large) center = center.subtract(Vec3.directionFromRotation(getXRot(), getYRot()).scale(1.3));
		PacketDistributor.sendToPlayersTrackingEntity(this, new RocketChairBloomPayload(center, large, star));
	}

	private void blowout() {
		automatic = false;
		bloom(memory, true);
		tumbleRate = random.nextBoolean() ? 14 : -14;
		rollRate = random.nextFloat() * 16 + 10;
		setDeltaMovement(getDeltaMovement().scale(0.45));
		if (getFirstPassenger() instanceof ServerPlayer player) YearEchoCriteriaTriggers.festival("wan_hu_firework").trigger(player);
		if (isVehicle()) getFirstPassenger().hurt(damageSources().generic(), 1);
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putBoolean("Bamboo", bamboo());
		tag.putDouble("Fuel", engine.fuel());
		tag.putFloat("Heat", engine.heat());
		tag.putInt("Spin", engine.spin());
		tag.putBoolean("Locked", engine.locked());
		tag.putBoolean("Automatic", automatic);
		if (!memory.isEmpty()) tag.put("Star", memory.save(registryAccess()));
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		entityData.set(VARIANT, tag.getBoolean("Bamboo"));
		engine.restore(tag.getDouble("Fuel"), tag.getFloat("Heat"), tag.getInt("Spin"), tag.getBoolean("Locked"));
		entityData.set(FUEL, (float) engine.fuel());
		entityData.set(HEAT, engine.heat());
		if (tag.contains("Star")) memory = ItemStack.parseOptional(registryAccess(), tag.getCompound("Star"));
		automatic = tag.getBoolean("Automatic");
		aimYaw = getYRot();
		aimPitch = -65;
		if (engine.locked()) tumbleRate = 14;
	}
}
