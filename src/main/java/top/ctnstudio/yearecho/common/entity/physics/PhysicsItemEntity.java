package top.ctnstudio.yearecho.common.entity.physics;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.api.physics.PhysicsBody;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.util.collision.OrientedBox;
import top.ctnstudio.yearecho.util.collision.PropPoseUtil;

public final class PhysicsItemEntity extends ItemEntity implements PhysicsBody {
	private static final EntityDataAccessor<Quaternionf> ROTATION = SynchedEntityData.defineId(
			PhysicsItemEntity.class, EntityDataSerializers.QUATERNION);
	private final Quaternionf previousRotation = new Quaternionf();
	private final Quaternionf rotation = new Quaternionf();
	private final Vector3f spin = new Vector3f();
	private long lastBlastTick = -10L;

	public PhysicsItemEntity(EntityType<? extends PhysicsItemEntity> type, Level level) {
		super(type, level);
	}

	public static PhysicsItemEntity create(Level level, ItemStack stack, int pickupDelay) {
		PhysicsItemEntity entity = new PhysicsItemEntity(YearEchoEntityTypes.PHYSICS_ITEM.get(), level);
		entity.setItem(stack.copy());
		entity.lifespan = stack.getEntityLifespan(level);
		entity.setPickUpDelay(Math.max(0, pickupDelay));
		return entity;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ROTATION, new Quaternionf());
	}

	@Override
	public void setAirborne(boolean airborne) {
		setOnGround(!airborne);
	}

	@Override
	public void setAngularVelocity(float pitch, float yaw, float roll) {
		spin.set(pitch, yaw, roll);
	}

	public Vec3 velocityAtOffset(Vec3 arm) {
		return getDeltaMovement().add(new Vec3(spin).scale(Math.PI / 180).cross(arm));
	}

	public void applyContactImpulse(OrientedBox shape, BodyMass mass, Vec3 arm, Vec3 impulse) {
		Vec3 change = impulse.scale(mass.inverseMass);
		setDeltaMovement(getDeltaMovement().add(change));
		spin.add(mass.angularResponse(shape, arm.cross(impulse)).scale(180 / Math.PI).toVector3f());
		if (change.y > .01) {
			setAirborne(true);
		}
		hasImpulse = true;
		hurtMarked = true;
	}

	@Override
	public Quaternionf getPhysicsRotation(float partialTick) {
		return PhysicsBody.interpolateRotation(previousRotation, rotation, partialTick);
	}

	@Override
	public boolean applyBlastImpulse(BlastField field, float upwardScale, float spinScale) {
		long now = level().getGameTime();
		if (level().isClientSide() || isRemoved() || now - lastBlastTick <= 1L) {
			return false;
		}
		lastBlastTick = now;
		Vec3 velocity = field.impulse(getBoundingBox(), upwardScale);
		Vec3 angular = field.spin(velocity, spinScale);
		setDeltaMovement(velocity);
		setAngularVelocity((float) angular.x, (float) angular.y, (float) angular.z);
		setAirborne(true);
		hasImpulse = true;
		hurtMarked = true;
		return true;
	}

	@Override
	public void tick() {
		double fallingSpeed = -getDeltaMovement().y;
		boolean grounded = onGround();
		super.tick();
		if (isRemoved()) {
			return;
		}
		previousRotation.set(rotation);
		if (level().isClientSide()) {
			rotation.set(entityData.get(ROTATION));
			return;
		}
		if (!grounded && onGround() && fallingSpeed > 0.2 && getDeltaMovement().y < fallingSpeed * 0.24) {
			setDeltaMovement(getDeltaMovement().x, fallingSpeed * 0.24, getDeltaMovement().z);
			setOnGround(false);
		}
		if (spin.lengthSquared() > 0.001F) {
			rotation.premul(PropPoseUtil.fromDegrees(spin.x, spin.y, spin.z)).normalize();
			entityData.set(ROTATION, new Quaternionf(rotation));
			spin.mul(onGround() ? 0.68F : 0.98F);
		}
	}

	@Override
	public boolean isPickable() {
		return isAlive();
	}

	@Override
	public ItemStack getPickedResult(@NotNull HitResult target) {
		return getItem().copyWithCount(1);
	}

	@Override
	public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
		if (isRemoved() || player.isSpectator() || hasPickUpDelay()) {
			return InteractionResult.PASS;
		}
		if (level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		int before = getItem().getCount();
		playerTouch(player);
		return isRemoved() || getItem().getCount() < before ? InteractionResult.CONSUME : InteractionResult.PASS;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putFloat("AngVelX", spin.x);
		tag.putFloat("AngVelY", spin.y);
		tag.putFloat("AngVelZ", spin.z);
		tag.putFloat("RotX", rotation.x);
		tag.putFloat("RotY", rotation.y);
		tag.putFloat("RotZ", rotation.z);
		tag.putFloat("RotW", rotation.w);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		spin.set(tag.getFloat("AngVelX"), tag.getFloat("AngVelY"), tag.getFloat("AngVelZ"));
		if (tag.contains("RotW")) {
			rotation.set(tag.getFloat("RotX"), tag.getFloat("RotY"), tag.getFloat("RotZ"), tag.getFloat("RotW")).normalize();
			previousRotation.set(rotation);
			entityData.set(ROTATION, new Quaternionf(rotation));
		}
	}
}
