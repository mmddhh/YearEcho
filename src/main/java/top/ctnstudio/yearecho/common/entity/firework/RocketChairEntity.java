package top.ctnstudio.yearecho.common.entity.firework;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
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
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.FuseExposure;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

public class RocketChairEntity extends Entity implements IPyroAnimatable {
	public static final double SEAT = 9.0 / 16;
	private static final EntityDataAccessor<Boolean> VARIANT = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> RUNNING = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> FUEL = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> HEAT = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Vector3f> ATTITUDE = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Quaternionf> ROTATION = SynchedEntityData.defineId(RocketChairEntity.class, EntityDataSerializers.QUATERNION);
	public static final byte IDLE = 0, CHARGE = 1, CRUISE = 2, POWDER = 3, ROCKET = 4, OVERHEAT_SPIN = 5, OVERHEAT_FALL = 6;
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final RocketChairEngine<ItemStack> engine = new RocketChairEngine<>();
	private ItemStack memory = ItemStack.EMPTY;
	private boolean forward, vertical, brake, ignitionHeld;
	private int steer, inputTicks, charge;
	private float aimYaw, headingYaw, prevHeading, flipPitch, steeringRate, yawRate, pitchRate, rollRate;
	private float kick, prevKick, kickRate, prevBank, bank;
	private final Quaternionf rotation = new Quaternionf();
	private final Quaternionf prevRotation = new Quaternionf();
	private boolean predicting;
	private int impactTicks, lerpSteps;
	private Vec3 targetPosition, serverPos, serverVelocity;
	private float targetYaw, targetPitch;

	public RocketChairEntity(EntityType<? extends RocketChairEntity> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(VARIANT, false).define(RUNNING, false).define(FUEL, 0F).define(HEAT, 0F)
				.define(COLOR, -1).define(MODE, IDLE).define(ATTITUDE, new Vector3f()).define(ROTATION, new Quaternionf());
	}

	public boolean bamboo() { return entityData.get(VARIANT); }
	public boolean running() { return entityData.get(RUNNING); }
	public float fuel() { return entityData.get(FUEL); }
	public float heat() { return entityData.get(HEAT); }
	public float boost() { return RocketChairEngine.boost(heat()); }
	public int color() { return entityData.get(COLOR); }
	public byte mode() { return entityData.get(MODE); }
	public float bank(float partial) { return Mth.lerp(partial, prevBank, bank); }
	public float recoil(float partial) { return Mth.lerp(partial, prevKick, kick); }
	public Quaternionf attitude(float partial) {
		if (level().isClientSide) {
			return prevRotation.slerp(rotation, partial, new Quaternionf()).rotateX(-recoil(partial) * Mth.DEG_TO_RAD);
		}
		return new Quaternionf(rotation).rotateX(-kick * Mth.DEG_TO_RAD);
	}

	public float headingYaw(float partial) {
		return Mth.rotLerp(partial, prevHeading, headingYaw);
	}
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
		return seatAnchor(1);
	}

	public Vec3 seatAnchor(float partial) {
		return getPosition(partial).add(0, SEAT, 0).add(new Vec3(attitude(partial).transform(new Vector3f(0, 0, 0.14F))));
	}

	public Vec3 eyeAnchor(float partial) {
		var rider = getControllingPassenger();
		if (rider == null) {
			return seatAnchor(partial);
		}
		float height = (float) (rider.getEyeHeight() - rider.getVehicleAttachmentPoint(this).y);
		return getPosition(partial).add(0, SEAT, 0).add(new Vec3(attitude(partial).transform(new Vector3f(0, height, 0.14F))));
	}

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player player ? player : null;
	}

	public static Quaternionf orientation(float yaw, float pitch, float bank) {
		return new Quaternionf().rotationYXZ(-yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD, bank * Mth.DEG_TO_RAD);
	}

	public boolean parked() {
		return onGround() && getDeltaMovement().lengthSqr() < 0.0025 && mode() == IDLE;
	}

	public void place(boolean bamboo, float fuel) {
		headingYaw = getYRot();
		rotation.rotationY(-headingYaw * Mth.DEG_TO_RAD);
		entityData.set(ROTATION, new Quaternionf(rotation));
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
		if (!(source.getDirectEntity() instanceof Player) || isVehicle() || isRemoved()) { return false; }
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
			if (!launch()) { return InteractionResult.FAIL; }
			if (!level().isClientSide) { FuseIgnitionUtil.consumeIgniter(player, hand, stack); }
		} else {
			if (isVehicle() || running() || mode() == CHARGE) {
				return InteractionResult.PASS;
			} else {
			if (isFuel(stack)) {
					if (fuel() >= 100) { return InteractionResult.FAIL; }
					if (level() instanceof ServerLevel level) {
						feed(stack, player, false);
						playSound(SoundEvents.BUNDLE_INSERT, 1, 1);
						level.sendParticles(ParticleTypes.CRIT, getX(), getY() + SEAT, getZ(), 10, 0.3, 0.2, 0.3, 0.06);
					}
				} else {
				if (stack.isEmpty() && player.isShiftKeyDown()) {
						if (!level().isClientSide) {
							player.getInventory().placeItemBackInInventory(recoveryStack());
							discard();
						}
					} else {
					if (!level().isClientSide) {
							for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(7), this::eligible)) {
								if (mob.getLeashHolder() == player && mob.startRiding(this)) {
									mob.dropLeash(true, true);
									return InteractionResult.CONSUME;
								}
							}
							if (!player.startRiding(this)) { return InteractionResult.PASS; }
						}
				}
			}
		}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	public static boolean isFuel(ItemStack stack) {
		return stack.is(Items.GUNPOWDER) || stack.is(Items.BLAZE_POWDER) || stack.is(Items.FIREWORK_ROCKET);
	}

	public void feed(ItemStack stack, Player player, boolean riding) {
		if (stack.is(Items.GUNPOWDER)) {
			engine.powder();
		} else {
			if (stack.is(Items.BLAZE_POWDER)) {
				engine.blazePowder();
			} else {
				var program = FireworkProgram.decode(ShowItems.data(stack));
				var fireworks = ShowItems.inherited(stack);
				int flight = program != null ? program.shot(0).flight() : fireworks == null ? 1 : Mth.clamp(fireworks.flightDuration(), 1, 3);
				boolean colored = program != null || fireworks != null && !fireworks.explosions().isEmpty();
				if (colored) {
					memory = new ItemStack(Items.FIREWORK_ROCKET);
					if (fireworks != null) { memory.set(DataComponents.FIREWORKS, fireworks); }
					if (program != null) { ShowItems.apply(memory, program); }
				}
				engine.rocket(flight, colored && (running() || charge > 0) ? memory : null);
			}
		}
		if (riding) {
			if (running() || charge > 0) {
				kickRate = stack.is(Items.GUNPOWDER) ? 8 : 13;
			}
			playSound(YearEchoSounds.ROCKET_CHAIR_BOOST.get(), 0.6F, 1);
		}
		entityData.set(FUEL, (float) engine.fuel());
		entityData.set(HEAT, engine.heat());
		stack.consume(1, player);
	}

	public boolean launch() {
		if (running() || mode() == CHARGE || fuel() <= 0 || isUnderWater() || mode() >= OVERHEAT_SPIN) {
			return false;
		}
		if (!level().isClientSide) {
			charge = 5;
			engine.burn();
			entityData.set(FUEL, (float) engine.fuel());
			entityData.set(MODE, CHARGE);
			playSound(YearEchoSounds.ROCKET_CHAIR_IGNITION.get(), 1, 1);
		}
		return true;
	}

	public void control(RocketChairInputPayload input) {
		boolean ignite = !ignitionHeld && (input.forward() || input.vertical());
		ignitionHeld = input.forward() || input.vertical();
		forward = input.forward();
		vertical = input.vertical();
		brake = input.brake();
		steer = Mth.clamp(input.steer(), -1, 1);
		aimYaw = Mth.wrapDegrees(input.lookYaw());
		inputTicks = 6;
		if (!level().isClientSide && ignite) {
			launch();
		}
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		ignitionHeld = false;
		inputTicks = 0;
		forward = vertical = brake = false;
		steer = 0;
		steeringRate = 0;
		predicting = false;
		serverPos = serverVelocity = null;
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
		Vec3 target = new Vec3(x, y, z);
		targetYaw = yaw;
		targetPitch = pitch;
		if (predictsFlight()) {
			lerpSteps = 0;
			if (position().distanceToSqr(target) > 16) {
				setPos(target);
				setOldPosAndRot();
				if (serverVelocity != null) {
					setDeltaMovement(serverVelocity);
				}
				serverPos = null;
			} else {
				serverPos = target;
			}
			return;
		}
		targetPosition = target;
		lerpSteps = Math.max(1, steps);
	}

	@Override
	public void lerpMotion(double x, double y, double z) {
		if (predictsFlight()) {
			serverVelocity = new Vec3(x, y, z);
		} else {
			serverVelocity = null;
			super.lerpMotion(x, y, z);
		}
	}

	private boolean predictsFlight() {
		return isControlledByLocalInstance() && mode() < OVERHEAT_SPIN && (mode() == CHARGE || running() && fuel() > 0);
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
			tickClient();
			return;
		}
		if (inputTicks > 0 && --inputTicks == 0) {
			forward = vertical = brake = false;
			steer = 0;
		}
		if (!isVehicle() && parked() && tickCount % 5 == 0) {
			for (Mob mob : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(0.12), this::eligible)) {
				if (!mob.isLeashed() && mob.startRiding(this)) { break; }
			}
		}
		if (isUnderWater() || engine.fuel() <= 0 || engine.locked()) {
			charge = 0;
			entityData.set(RUNNING, false);
		} else {
			if (charge > 0 && --charge == 0) {
				entityData.set(RUNNING, true);
			}
		}
		boolean automatic = !(getFirstPassenger() instanceof Player);
		float environment = engine.heat() > 0 || running() ? cooling(level) : 1;
		if (charge == 0 && engine.thermalTick(running(), automatic, bamboo(), level.dimension() == Level.NETHER, isUnderWater(), environment)) {
			blowout(level);
		}
		if (engine.locked()) {
			entityData.set(RUNNING, false);
		}
		rotate(flightMode(running(), charge > 0));
		boolean powered = running() || engine.spin() > 0 && engine.fuel() > 0;
		fly(powered, engine.speed());
		engine.advance(powered || charge > 0, item -> bloom(item, false));
		if (engine.fuel() <= 0 || isUnderWater()) {
			entityData.set(RUNNING, false);
			charge = 0;
		}
		syncFlight(running(), charge > 0);
		entityData.set(FUEL, (float) engine.fuel());
	}

	private void tickClient() {
		prevRotation.set(rotation);
		prevHeading = headingYaw;
		prevKick = kick;
		prevBank = bank;
		var state = entityData.get(ATTITUDE);
		var authoritative = entityData.get(ROTATION);
		kick = state.y;
		if (impactTicks > 0) {
			impactTicks--;
		}
		boolean local = predictsFlight();
		if (!local || !predicting) {
			rotation.set(authoritative).normalize();
			readAngles();
			bank = state.x;
			pitchRate = state.z;
			steeringRate = 0;
			if (tickCount == 1) {
				prevRotation.set(rotation);
				prevHeading = headingYaw;
				prevKick = kick;
				prevBank = bank;
			}
			if (serverVelocity != null) {
				setDeltaMovement(serverVelocity);
				serverVelocity = null;
			}
		} else {
			if (Math.abs(rotation.dot(authoritative)) < Mth.cos(4 * Mth.DEG_TO_RAD)) {
				// 四元数点积是姿态夹角一半的余弦，q 与 -q 表示同一姿态。
				rotation.slerp(authoritative, 0.22F).normalize();
				readAngles();
			}
		}
		predicting = local;
		if (!local) {
			if (serverPos != null) {
				targetPosition = serverPos;
				serverPos = null;
				lerpSteps = 1;
			}
			if (lerpSteps > 0) {
				lerpPositionAndRotationStep(lerpSteps--, targetPosition.x, targetPosition.y, targetPosition.z, targetYaw, targetPitch);
			}
			return;
		}
		if (lerpSteps > 0) {
			serverPos = targetPosition;
			lerpSteps = 0;
		}
		// 只在新回包到达时修正步进前的误差，避免持续追逐过时的坐标。
		if (serverPos != null) {
			if (position().distanceToSqr(serverPos) > 0.06 * 0.06) {
				setPos(position().lerp(serverPos, 0.22));
			}
			serverPos = null;
		}
		rotate(mode());
		bank = yawRate;
		fly(running(), RocketChairEngine.speed(fuel(), heat()));
	}

	private byte flightMode(boolean powered, boolean charging) {
		if (engine.spin() > 0) { return OVERHEAT_SPIN; }
		if (engine.locked()) { return OVERHEAT_FALL; }
		if (charging) { return CHARGE; }
		if (!powered) { return IDLE; }
		if (engine.colorSource() != null) { return ROCKET; }
		return engine.heat() > RocketChairEngine.CRUISE_HEAT ? POWDER : CRUISE;
	}

	private void syncFlight(boolean powered, boolean charging) {
		entityData.set(MODE, flightMode(powered, charging));
		entityData.set(HEAT, engine.heat());
		entityData.set(ROTATION, new Quaternionf(rotation));
		entityData.set(ATTITUDE, new Vector3f(rollRate + yawRate, kick, pitchRate));
		var star = engine.colorSource();
		int color = -1;
		if (star != null) {
			var stars = ShowItems.inherited(star).explosions();
			var colors = stars.get((tickCount / 4) % stars.size()).colors();
			if (!colors.isEmpty()) { color = colors.getInt((tickCount / 2) % colors.size()); }
		}
		entityData.set(COLOR, color);
	}

	private void rotate(byte flight) {
		var rider = getControllingPassenger();
		float response = bamboo() ? 1.18F : 1;
		if (flight >= OVERHEAT_SPIN) {
			if (flight == OVERHEAT_SPIN) {
				yawRate = 20;
				rollRate = 29;
				pitchRate = 8;
			}
			if (flight == OVERHEAT_SPIN || !onGround() && !isInWater()) {
				rotation.rotateYXZ(-yawRate * Mth.DEG_TO_RAD, pitchRate * Mth.DEG_TO_RAD, rollRate * Mth.DEG_TO_RAD).normalize();
			}
			readAngles();
		} else {
			if (rider != null && flight != IDLE && !vertical) {
				int pitchInput = (forward ? 1 : 0) - (brake ? 1 : 0);
				pitchRate = Mth.clamp(pitchRate * (pitchInput == 0 ? 0.35F : 0.72F) + pitchInput * 3.1F * response,
						-11.5F * response, 11.5F * response);
				if (Math.abs(pitchRate) < 0.01F) {
					pitchRate = 0;
				}
				steeringRate = Mth.lerp(0.38F, steeringRate, steer * 4.5F);
				if (Math.abs(steeringRate) < 0.01F) {
					steeringRate = 0;
				}
				float turn = inputTicks > 0 ? Mth.wrapDegrees(aimYaw - headingYaw) : 0;
				yawRate = Mth.clamp(turn * 0.4F, -14, 14) + steeringRate;
				headingYaw = Mth.wrapDegrees(headingYaw + yawRate);
				flipPitch = Mth.wrapDegrees(flipPitch + pitchRate);
				rollRate = 0;
				rotation.rotationY(-headingYaw * Mth.DEG_TO_RAD).rotateX(flipPitch * Mth.DEG_TO_RAD).normalize();
				// 键盘转向同时带动视线，下一次鼠标采样不会反向抵消偏航。
				aimYaw = Mth.wrapDegrees(aimYaw + steeringRate);
				if (level().isClientSide && steeringRate != 0) {
					rider.setYRot(rider.getYRot() + steeringRate);
				}
			} else {
				pitchRate = rollRate = yawRate = steeringRate = 0;
				if (flight != IDLE || onGround() || vertical) {
					rotation.slerp(new Quaternionf().rotationY(-headingYaw * Mth.DEG_TO_RAD), 0.24F * response).normalize();
					readAngles();
				}
			}
		}
		setYRot(headingYaw);
		setXRot(flipPitch);
		if (!level().isClientSide) {
			kickRate = kickRate * 0.67F - kick * 0.18F;
			kick = Mth.clamp(kick + kickRate, -5, 20);
		}
	}

	// 局部 X 轴不随前后翻转改变，倒飞时不能用前向量的水平投影求偏航。
	private void readAngles() {
		var right = rotation.transformPositiveX(new Vector3f());
		if (right.x * right.x + right.z * right.z > 1E-8F) {
			headingYaw = (float) Math.atan2(right.z, right.x) * Mth.RAD_TO_DEG;
		}
		flipPitch = (float) Math.atan2(-rotation.transformPositiveZ(new Vector3f()).y,
				rotation.transformPositiveY(new Vector3f()).y) * Mth.RAD_TO_DEG;
	}

	private void fly(boolean powered, double speed) {
		var level = level();
		Vec3 motion = getDeltaMovement();
		if (isInWater() && (!powered || isUnderWater())) {
			motion = motion.scale(0.8).add(0, 0.04, 0);
		} else {
			if (powered) {
				motion = poweredMotion(motion, attitude(1), speed, bamboo(), vertical);
			} else {
				motion = motion.scale(onGround() ? 0.86 : 0.985).add(0, -0.055, 0);
			}
		}
		setDeltaMovement(motion);
		int steps = Math.max(1, Mth.ceil(motion.length() / 0.45));
		Vec3 step = motion.scale(1.0 / steps);
		for (int i = 0; i < steps; i++) {
			if (!level.hasChunkAt(BlockPos.containing(position().add(step)))) {
				setDeltaMovement(Vec3.ZERO);
				return;
			}
			move(MoverType.SELF, step);
			if (!isInWater() && level.getFluidState(blockPosition()).is(FluidTags.WATER)) {
				updateInWaterStateAndDoFluidPushing();
			}
			if (verticalCollision || horizontalCollision || isUnderWater()) { break; }
		}
		Vec3 after = getDeltaMovement();
		if (verticalCollision) { setDeltaMovement(after.x, 0, after.z); }
		if (isInWater()) { return; }
		double wall = horizontalCollision ? motion.subtract(after).horizontalDistance() : 0;
		double impact = Math.max(wall, verticalCollision ? Math.abs(motion.y) : 0);
		if (impact > 0.7) {
			setDeltaMovement(after.x * 0.7 - (motion.x - after.x) * 0.48, Math.min(0.42, impact * 0.28),
					after.z * 0.7 - (motion.z - after.z) * 0.48);
		}
		if (!(level instanceof ServerLevel server)) {
			return;
		}
		if (onGround() && motion.y < -0.12) {
			kickRate = 4;
		}
		if (impact > 0.7) {
			server.broadcastEntityEvent(this, (byte) 61);
			playSound(SoundEvents.WOOD_BREAK, 1, 0.7F);
			if (isVehicle()) {
				getFirstPassenger().hurt(damageSources().flyIntoWall(), (float) ((impact - 0.55) * (bamboo() ? 5 : 4)));
			}
		}
		if (impact > 0.7 || onGround() && motion.horizontalDistance() > 0.28) {
			server.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.1, getZ(), 12, 0.4, 0.12, 0.4, 0.12);
		}
	}

	private static Vec3 poweredMotion(Vec3 velocity, Quaternionf pose, double speed, boolean bamboo, boolean vertical) {
		double response = 0.12 * (bamboo ? 1.18 : 1);
		Vec3 direction = new Vec3(pose.transformPositiveY(new Vector3f()));
		double gravity = 0.055;
		Vec3 motion = velocity.scale(1 - response).add(direction.scale(speed * response + gravity)).add(0, -gravity, 0);
		return vertical ? motion.multiply(0.82, 1, 0.82) : motion;
	}

	@Override
	public void handleEntityEvent(byte event) {
		if (event == 61) {
			impactTicks = 8;
		}
		else {
			super.handleEntityEvent(event);
		}
	}

	private void bloom(ItemStack star, boolean large) {
		Vec3 center = position().add(0, SEAT, 0);
		if (!large) {
			center = center.subtract(Vec3.directionFromRotation(getXRot(), getYRot()).scale(1.3));
		}
		PacketDistributor.sendToPlayersTrackingEntity(this, new RocketChairBloomPayload(center, large, star));
	}

	private void blowout(ServerLevel level) {
		entityData.set(RUNNING, false);
		entityData.set(FUEL, 0F);
		level.playSound(null, getX(), getY() + SEAT, getZ(), SoundEvents.GENERIC_EXPLODE.value(),
				SoundSource.BLOCKS, 1, 0.7F * (1 + (random.nextFloat() - random.nextFloat()) * 0.2F));
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + SEAT, getZ(), 1, 0, 0, 0, 0);
		bloom(memory, true);
		pitchRate = random.nextBoolean() ? 14 : -14;
		yawRate = random.nextFloat() * 24 - 12;
		rollRate = random.nextFloat() * 16 + 10;
		setDeltaMovement(getDeltaMovement().scale(0.45));
		if (getFirstPassenger() instanceof ServerPlayer player) { YearEchoCriteriaTriggers.festival("wan_hu_firework").trigger(player); }
		if (isVehicle()) { getFirstPassenger().hurt(damageSources().generic(), 1); }
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putBoolean("Bamboo", bamboo());
		tag.putDouble("Fuel", engine.fuel());
		tag.putFloat("Heat", engine.heat());
		tag.putInt("Spin", engine.spin());
		tag.putBoolean("Locked", engine.locked());
		tag.putBoolean("Running", running());
		tag.putFloat("HeadingYaw", headingYaw);
		tag.putFloat("FlipPitch", flipPitch);
		tag.putFloat("RotX", rotation.x);
		tag.putFloat("RotY", rotation.y);
		tag.putFloat("RotZ", rotation.z);
		tag.putFloat("RotW", rotation.w);
		if (!memory.isEmpty()) { tag.put("Star", memory.save(registryAccess())); }
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		entityData.set(VARIANT, tag.getBoolean("Bamboo"));
		engine.restore(tag.getDouble("Fuel"), tag.getFloat("Heat"), tag.getInt("Spin"), tag.getBoolean("Locked"));
		entityData.set(FUEL, (float) engine.fuel());
		entityData.set(HEAT, engine.heat());
		if (tag.contains("Star")) { memory = ItemStack.parseOptional(registryAccess(), tag.getCompound("Star")); }
		entityData.set(RUNNING, tag.getBoolean("Running") && engine.fuel() > 0 && !engine.locked());
		if (tag.contains("RotW")) {
			rotation.set(tag.getFloat("RotX"), tag.getFloat("RotY"), tag.getFloat("RotZ"), tag.getFloat("RotW"));
			float lengthSquared = rotation.lengthSquared();
			if (lengthSquared > 1E-8F && Float.isFinite(lengthSquared)) { rotation.normalize(); } else { rotation.identity(); }
		} else {
			rotation.rotationY(-getYRot() * Mth.DEG_TO_RAD);
		}
		if (tag.contains("HeadingYaw") && tag.contains("FlipPitch")) {
			headingYaw = tag.getFloat("HeadingYaw");
			flipPitch = tag.getFloat("FlipPitch");
		} else {
			readAngles();
		}
		setYRot(headingYaw);
		setXRot(flipPitch);
		if (engine.locked()) { pitchRate = 14; }
		syncFlight(running(), false);
	}
}
