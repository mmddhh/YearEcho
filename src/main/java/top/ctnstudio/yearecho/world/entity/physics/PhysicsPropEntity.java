package top.ctnstudio.yearecho.world.entity.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.api.physics.PhysicsMaterial;
import top.ctnstudio.yearecho.server.physics.PropTicks;
import top.ctnstudio.yearecho.server.physics.EntityMotion;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.util.collision.PropPoseUtil;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@SuppressWarnings("deprecation")
public abstract class PhysicsPropEntity extends Entity implements IPhysicsBody {
	static final double SETTLE_SPEED_Y = 0.14;
	static final double GROUND_IMPACT_SPEED_Y = 0.08;
	static final double SETTLE_SPEED_HORIZ_SQR = 0.0025;
	static final double IMPACT_IMPULSE_FACTOR = 0.6;
	static final double MAX_CONTACT_TORQUE_DEG = 20.0;
	static final float MAX_ANGULAR_SPEED_DEG = 45.0F;
	private static final double PROP_RESTITUTION = 0.10;
	private static final double PROP_CONTACT_FRICTION = 0.30;
	static final double MAX_CONTACT_SEPARATION = 0.20;
	private static final double SUPPORT_REACH = 0.06;
	private static final double SUPPORT_STEP = 0.16;
	private static final double BLOCK_MTV_SKIN = 1.0E-4;
	private static final float SLEEP_SPIN_SQR = 0.25F;
	private static final double CONTACT_TORQUE_SCALE = 0.55;
	private static final double STATIC_EQUILIBRIUM_LEVER_SQR = 1.0E-4;
	private static final double UPWARD_NORMAL_RATIO = 0.5;
	private static final double CARRY_PROBE_DEPTH = 0.12;
	private static final float CLIENT_ROTATION_CORRECTION = 0.35F;
	private static final float CLIENT_ROTATION_CONVERGED_DOT = 0.999999F;
	private static final String ANG_VEL_X_TAG = "AngVelX";
	private static final String ANG_VEL_Y_TAG = "AngVelY";
	private static final String ANG_VEL_Z_TAG = "AngVelZ";
	private static final String AIRBORNE_TAG = "Airborne";
	private static final String ROT_X_TAG = "RotX";
	private static final String ROT_Y_TAG = "RotY";
	private static final String ROT_Z_TAG = "RotZ";
	private static final String ROT_W_TAG = "RotW";
	private static final String BLOCK_GLUE_TAG = "BlockGlue";
	private static final String ENTITY_GLUE_TAG = "EntityGlue";
	private static final double GLUE_SURFACE_TOLERANCE = 0.001;
	private static final double DEFAULT_GLUE_STRETCH = 0.65;
	private static final String FIXED_ROTATION_TAG = "FixedRotation";
	private static final String CHILD_CONTACT_TAG = "ChildContact";
	private static final EntityDataAccessor<Float> ANG_VEL_X = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> ANG_VEL_Y = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> ANG_VEL_Z = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> AIRBORNE = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Quaternionf> CONTACT_ROTATION = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.QUATERNION);
	private static final EntityDataAccessor<Optional<UUID>> CONTACT_SUPPORT = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.OPTIONAL_UUID);
	private static final EntityDataAccessor<Boolean> GLUED = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Optional<UUID>> GLUE_ANCHOR = SynchedEntityData.defineId(
			PhysicsPropEntity.class, EntityDataSerializers.OPTIONAL_UUID);
	private final Quaternionf rotation = new Quaternionf();
	private final Quaternionf previousRotation = new Quaternionf();
	private final Quaternionf clientRotationTarget = new Quaternionf();
	private @Nullable Entity topSupport;
	private Vec3 lastSupportPosition = Vec3.ZERO;
	private Vec3 supportLocalPoint = Vec3.ZERO;
	private @Nullable AABB sleepSupportBounds;
	private @Nullable PropRestState rest;
	private boolean physicsSleeping;
	private long skippedFreeTick = Long.MIN_VALUE;
	private Vec3 force = Vec3.ZERO;
	private Vec3 torque = Vec3.ZERO;
	private @Nullable Set<PhysicsPropEntity> sleepingRiders;
	private BlockPos glueBlock;
	private Vec3 glueHitPoint;
	private Direction glueFace;
	private @Nullable EntityGlueAnchor entityGlue;
	private @Nullable Quaternionf fixedRotation;
	private Vec3 ropeChildLocalPoint = Vec3.ZERO;
	private long lastBlastTick = -10L;
	private boolean clientRotationAnchored;
	private boolean correctingClientRotation;
	private @Nullable ClientMotion clientMotion;

	protected PhysicsPropEntity(EntityType<? extends PhysicsPropEntity> type, Level level) {
		super(type, level);
		this.noPhysics = false;
		refreshContactBoundingBox();
	}

	public static boolean hasGlueSurface(Level level, BlockPos blockPos, Vec3 hitPoint, Direction face) {
		if (!level.hasChunkAt(blockPos)) {
			return false;
		}
		VoxelShape shape = level.getBlockState(blockPos).getCollisionShape(level, blockPos);
		Vec3 localPoint = hitPoint.subtract(Vec3.atLowerCornerOf(blockPos));
		Vec3 offset = Vec3.atLowerCornerOf(face.getNormal()).scale(GLUE_SURFACE_TOLERANCE);
		BlockHitResult hit = shape.clip(localPoint.add(offset), localPoint.subtract(offset), BlockPos.ZERO);
		return hit != null && !hit.isInside() && hit.getDirection() == face;
	}

	private static Vec3 localRopePoint(Entity entity, Vec3 point) {
		Vec3 pivot = entity.position().add(EntityGlueAnchor.pivotOffset(entity));
		return EntityGlueAnchor.transform(EntityGlueAnchor.rotationOf(entity).conjugate(), point.subtract(pivot));
	}

	private static Vec3 worldRopePoint(Entity entity, Vec3 localPoint) {
		Vec3 pivot = entity.position().add(EntityGlueAnchor.pivotOffset(entity));
		return pivot.add(EntityGlueAnchor.transform(EntityGlueAnchor.rotationOf(entity), localPoint));
	}

	private static boolean dependsOn(Entity anchor, Entity dependent, ServerLevel server) {
		Set<UUID> visited = new HashSet<>();
		for (Entity current = anchor; current != null; ) {
			if (current == dependent || !visited.add(current.getUUID())) {
				return true;
			}
			if (current.getVehicle() != null) {
				current = current.getVehicle();
			} else {
				if (current instanceof PhysicsPropEntity prop) {
					current = prop.entityGlue != null ? server.getEntity(prop.entityGlue.anchorId) : prop.topSupport;
				} else {
					return false;
				}
			}
		}
		return false;
	}

	private static boolean hasSpin(float angX, float angY, float angZ) {
		return angX != 0.0F || angY != 0.0F || angZ != 0.0F;
	}

	static Vec3 limitLength(Vec3 vector, double maximum) {
		double lengthSqr = vector.lengthSqr();
		return lengthSqr > maximum * maximum ? vector.scale(maximum / Math.sqrt(lengthSqr)) : vector;
	}

	private static float spinSpeedSqr(float angX, float angY, float angZ) {
		return angX * angX + angY * angY + angZ * angZ;
	}

	private static boolean isInStaticEquilibrium(OrientedBox obb) {
		Vec3 contact = obb.deepestContactPoint(new Vec3(0.0, 1.0, 0.0));
		Vec3 lever = contact.subtract(obb.center());
		return lever.x * lever.x + lever.z * lever.z <= STATIC_EQUILIBRIUM_LEVER_SQR;
	}

	private static float clampAngularSpeed(float value) {
		return Mth.clamp(value, -MAX_ANGULAR_SPEED_DEG, MAX_ANGULAR_SPEED_DEG);
	}

	private static boolean overlapsFootprint(AABB first, AABB second) {
		return !(first.maxX > second.minX)
				|| !(first.minX < second.maxX)
				|| !(first.maxZ > second.minZ)
				|| !(first.minZ < second.maxZ);
	}

	private static double contactInverseInertia(OrientedBox box) {
		return 0.25 / Math.max(0.02, box.halfExtents().lengthSqr() / 3.0);
	}

	private static double supportFraction(OrientedBox moving, OrientedBox support, Vec3 down, double referenceDrop) {
		double earliest = Double.POSITIVE_INFINITY;
		for (OrientedBox part : moving.parts()) {
			for (OrientedBox surface : support.parts()) {
				if (part.center().y - referenceDrop <= surface.center().y) {
					continue;
				}
				double hit = part.sweep(surface, down);
				if (hit <= 0.0 || hit > 1.0 || hit >= earliest) {
					continue;
				}
				Vec3 normal = part.move(down.scale(hit).add(0.0, -BLOCK_MTV_SKIN, 0.0)).minimumTranslationVector(surface);
				if (normal != null && normal.y > UPWARD_NORMAL_RATIO * normal.length()) {
					earliest = hit;
				}
			}
		}
		return earliest;
	}

	private static boolean finite(Vec3 vector) {
		return Double.isFinite(vector.lengthSqr());
	}

	static Vec3 contactVelocity(Entity other) {
		if (!(other instanceof Player player)) {
			return other.getDeltaMovement();
		}
		Vec3 travel = player.position().subtract(player.xo, player.yo, player.zo);
		if (travel.lengthSqr() > 1.0) {
			return Vec3.ZERO;
		}
		return limitLength(travel, 0.38);
	}

	private boolean hasContactState() {
		return rotation != null && previousRotation != null && entityData != null;
	}

	@Override
	protected @NotNull AABB makeBoundingBox() {
		return hasContactState() ? EntityContactBoxes.bounds(this) : super.makeBoundingBox();
	}

	protected void refreshContactBoundingBox() {
		if (hasContactState()) {
			setBoundingBox(EntityContactBoxes.bounds(this));
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ANG_VEL_X, 0.0F);
		builder.define(ANG_VEL_Y, 0.0F);
		builder.define(ANG_VEL_Z, 0.0F);
		builder.define(AIRBORNE, false);
		builder.define(CONTACT_ROTATION, new Quaternionf());
		builder.define(CONTACT_SUPPORT, Optional.empty());
		builder.define(GLUED, false);
		builder.define(GLUE_ANCHOR, Optional.empty());
	}

	public float getAngVelX() {
		return entityData.get(ANG_VEL_X);
	}

	public float getAngVelY() {
		return entityData.get(ANG_VEL_Y);
	}

	public float getAngVelZ() {
		return entityData.get(ANG_VEL_Z);
	}

	@Override
	public void setAngularVelocity(float velX, float velY, float velZ) {
		if (physicsSleeping && hasSpin(velX, velY, velZ)) {
			wakePhysics();
		}
		boolean spinning = hasSpin(getAngVelX(), getAngVelY(), getAngVelZ());
		entityData.set(ANG_VEL_X, velX);
		entityData.set(ANG_VEL_Y, velY);
		entityData.set(ANG_VEL_Z, velZ);
		if (!level().isClientSide && spinning != hasSpin(velX, velY, velZ)) {
			syncContactRotation();
		}
	}

	public boolean isAirborne() {
		return entityData.get(AIRBORNE);
	}

	@Override
	public void setAirborne(boolean airborne) {
		entityData.set(AIRBORNE, airborne);
	}

	public float getRenderRotX(float partialTick) {
		return (float) Math.toDegrees(getPhysicsRotation(partialTick).getEulerAnglesYXZ(new Vector3f()).x);
	}

	public float getRenderRotY(float partialTick) {
		return (float) Math.toDegrees(getPhysicsRotation(partialTick).getEulerAnglesYXZ(new Vector3f()).y);
	}

	public float getRenderRotZ(float partialTick) {
		return (float) Math.toDegrees(getPhysicsRotation(partialTick).getEulerAnglesYXZ(new Vector3f()).z);
	}

	@Override
	public Quaternionf getPhysicsRotation(float partialTick) {
		return IPhysicsBody.interpolateRotation(previousRotation, rotation, partialTick);
	}

	public Quaternionf copyPhysicsRotation(Quaternionf destination) {
		return destination.set(rotation);
	}

	public void setPhysicsRotation(Quaternionf initialRotation) {
		if (physicsSleeping) {
			wakePhysics();
		}
		rotation.set(initialRotation).normalize();
		previousRotation.set(rotation);
		if (!level().isClientSide) {
			syncContactRotation();
		}
		refreshContactBoundingBox();
	}

	protected void freezePhysicsRotation() {
		if (!level().isClientSide) {
			previousRotation.set(rotation);
			setAngularVelocity(0.0F, 0.0F, 0.0F);
			syncContactRotation();
		}
	}

	protected void resolveBlockInterpenetration() {
		if (!level().isClientSide) {
			FreeMotion.separate(this, null);
		}
	}

	public boolean attachToBlock(BlockPos blockPos, Vec3 hitPoint, Direction face) {
		if (level().isClientSide
				|| isRemoved()
				|| isPassenger()
				|| !hasGlueSurface(level(), blockPos, hitPoint, face)) {
			return false;
		}
		anchorToBlock(blockPos, hitPoint, face);
		return true;
	}

	private void anchorToBlock(BlockPos blockPos, Vec3 hitPoint, Direction face) {
		detachGlue();
		entityGlue = null;
		glueBlock = blockPos.immutable();
		glueHitPoint = hitPoint;
		glueFace = face;
		if (sticksOnContact()) {
			fixedRotation = new Quaternionf(rotation);
		}
		ropeChildLocalPoint = localRopePoint(this, hitPoint);
		enableGlue();
	}

	public boolean attachToEntity(Entity anchor, Vec3 hitPoint) {
		if (!(level() instanceof ServerLevel server)
				|| isRemoved()
				|| isPassenger()
				|| anchor.level() != server
				|| !anchor.isAlive()
				|| !anchor.isAddedToLevel()
				|| !Double.isFinite(hitPoint.x)
				|| !Double.isFinite(hitPoint.y)
				|| !Double.isFinite(hitPoint.z)
				|| dependsOn(anchor, this, server)) {
			return false;
		}
		detachGlue();
		entityGlue = new EntityGlueAnchor(anchor, hitPoint);
		if (sticksOnContact()) {
			fixedRotation = EntityGlueAnchor.rotationOf(anchor).conjugate().mul(rotation).normalize();
			PropTicks.deferFixed(server, this);
		}
		ropeChildLocalPoint = localRopePoint(this, hitPoint);
		glueBlock = null;
		glueHitPoint = null;
		glueFace = null;
		enableGlue();
		return true;
	}

	protected boolean sticksOnContact() {
		return false;
	}

	public boolean isRigidlyAttached() {
		return fixedRotation != null && isGlued();
	}

	private void enableGlue() {
		if (fixedRotation != null) {
			setAirborne(false);
			setDeltaMovement(Vec3.ZERO);
			freezePhysicsRotation();
		}
		wakePhysics();
		setTopSupport(null);
		entityData.set(GLUE_ANCHOR, Optional.ofNullable(ropeAnchorId()));
		entityData.set(GLUED, true);
		if (level() instanceof ServerLevel server) {
			PropTicks.track(server, this);
		}
	}

	// 两个接触点必须重合，朝向相对于锚点固定，关节不能自由转动。
	public void followFixedAnchor() {
		if (fixedRotation == null || isRemoved()) {
			return;
		}
		Entity anchor = entityGlue == null ? null : entityGlue.lastAnchor;
		if (entityGlue != null && (anchor == null || !anchor.isAlive())) {
			return;
		}
		Vec3 point = anchor == null ? glueHitPoint : worldRopePoint(anchor, entityGlue.localContact);
		Quaternionf pose = anchor == null ? fixedRotation : EntityGlueAnchor.rotationOf(anchor).mul(fixedRotation).normalize();
		Vec3 pivot = point.subtract(EntityGlueAnchor.transform(pose, ropeChildLocalPoint));
		Vec3 position = pivot.subtract(EntityGlueAnchor.pivotOffset(this));
		if (!rotation.equals(pose)) {
			rotation.set(pose);
			syncContactRotation();
		}
		setPos(position);
		setDeltaMovement(Vec3.ZERO);
		setAngularVelocity(0, 0, 0);
		setAirborne(false);
	}

	public boolean isGlued() {
		return entityData.get(GLUED);
	}

	public boolean isGluedTo(Entity entity) {
		return entityData.get(GLUE_ANCHOR).filter(entity.getUUID()::equals).isPresent();
	}

	public void detachGlue() {
		if (level().isClientSide || !isGlued()) {
			return;
		}
		wakePhysics();
		if (level() instanceof ServerLevel server) {
			PropTicks.untrack(server, this);
		}
		glueBlock = null;
		glueHitPoint = null;
		glueFace = null;
		entityGlue = null;
		fixedRotation = null;
		ropeChildLocalPoint = Vec3.ZERO;
		entityData.set(GLUE_ANCHOR, Optional.empty());
		entityData.set(GLUED, false);
	}

	protected double getMaxGlueStretch() {
		return DEFAULT_GLUE_STRETCH;
	}

	/**
	 * 绳索默认只在拉紧时施力，并允许少量伸长。
	 * 物理链条也可以改用固定距离关节，
	 * 两种约束共用同一套解算器和接触流形。
	 */
	protected boolean isRigidRopeConnection() {
		return false;
	}

	protected double getRopeConstraintLength() {
		return 0.06;
	}

	boolean ropeIsRigid() {
		return isRigidRopeConnection();
	}

	double ropeConstraintLength() {
		return Math.max(0.0, getRopeConstraintLength());
	}

	public boolean usesRopeSolver() {
		if (isRigidlyAttached()) {
			return false;
		}
		return isGlued() || (level() instanceof ServerLevel && PropTicks.isRopeParent(this));
	}

	public @Nullable UUID ropeAnchorId() {
		return entityGlue == null ? null : entityGlue.anchorId;
	}

	public @Nullable Vec3 ropeFixedPoint() {
		return glueHitPoint;
	}

	public Vec3 ropeAnchorPoint(Entity anchor) {
		return worldRopePoint(anchor, entityGlue == null ? Vec3.ZERO : entityGlue.localContact);
	}

	public Vec3 previousRopeAnchorPoint(Entity anchor) {
		Vec3 current = ropeAnchorPoint(anchor);
		EntityGlueAnchor glue = entityGlue;
		if (glue == null || !glue.anchorId.equals(anchor.getUUID())) {
			return current;
		}
		long tick = level().getGameTime();
		if (glue.anchorSampleTick != tick) {
			glue.previousSample = glue.sampledAnchorPoint != null && glue.anchorSampleTick == tick - 1
					? glue.sampledAnchorPoint : current;
		}
		glue.sampledAnchorPoint = current;
		glue.anchorSampleTick = tick;
		return glue.previousSample;
	}

	public Vec3 ropeChildPoint() {
		return worldRopePoint(this, ropeChildLocalPoint);
	}

	boolean ropeMovable() {
		return respondsToPhysics();
	}

	public boolean isPhysicsSleeping() {
		return physicsSleeping;
	}

	@Override
	public void setDeltaMovement(@NotNull Vec3 movement) {
		if (physicsSleeping && movement.lengthSqr() > 0.0) {
			wakePhysics();
		}
		super.setDeltaMovement(movement);
	}

	public void wakePhysics() {
		rest = null;
		if (!physicsSleeping) {
			return;
		}
		physicsSleeping = false;
		sleepSupportBounds = null;
		EntityMotion.untrackSleeping(this);
		if (topSupport instanceof PhysicsPropEntity prop && prop.sleepingRiders != null) {
			prop.sleepingRiders.remove(this);
		}
		PropTicks.wakeSleepingGroup(this);
		if (sleepingRiders != null && !sleepingRiders.isEmpty()) {
			for (PhysicsPropEntity rider : List.copyOf(sleepingRiders)) {
				rider.wakePhysics();
			}
		}
		if (skippedFreeTick == level().getGameTime() && !isRemoved()) {
			EntityMotion.queueFreeWake(this);
		}
	}

	public void resumeFreePhysicsAfterWake() {
		if (skippedFreeTick == level().getGameTime()
				&& !physicsSleeping
				&& respondsToPhysics()
				&& !usesRopeSolver()) {
			skippedFreeTick = Long.MIN_VALUE;
			runFreeMotionAfterWake();
		}
	}

	protected void runFreeMotionAfterWake() {
		tickFreePhysics();
		if (!rotation.equals(previousRotation) || hasSpin(getAngVelX(), getAngVelY(), getAngVelZ())) {
			syncContactRotation();
		}
		refreshContactBoundingBox();
	}

	public boolean canSleepAfterMotion(boolean supported, double ropeExcess) {
		if (!supported || ropeExcess > PropRestState.TOLERANCE || !respondsToPhysics() || !quietForSleep()) {
			rest = null;
			return false;
		}
		Entity anchor = entityGlue == null ? null : entityGlue.lastAnchor;
		if (entityGlue != null && (anchor == null || !anchor.isAlive())) {
			rest = null;
			return false;
		}
		long tick = level().getGameTime();
		Vec3 anchorPoint = anchor == null ? null : ropeAnchorPoint(anchor);
		Vec3 supportPoint = supportSample();
		if (rest == null || !rest.continuous(tick)
				|| rest.hasDrifted(position(), rotation, rotationRadius(), anchorPoint, supportPoint)) {
			rest = new PropRestState(position(), rotation, anchorPoint, supportPoint, tick);
		}
		if (!rest.ready(tick)) {
			return false;
		}
		if (!rest.watchBlocks(level(), getBoundingBox())) {
			rest = null;
			return false;
		}
		return true;
	}

	private boolean quietForSleep() {
		if (getDeltaMovement().lengthSqr() > PropRestState.TOLERANCE * PropRestState.TOLERANCE) return false;
		if (spinSpeedSqr(getAngVelX(), getAngVelY(), getAngVelZ()) > SLEEP_SPIN_SQR) return false;

		return !Double.isFinite(fluidSurface(getBoundingBox().minY));
	}

	private double rotationRadius() {
		AABB bounds = getBoundingBox();
		return 0.5 * Math.sqrt(bounds.getXsize() * bounds.getXsize() + bounds.getYsize() * bounds.getYsize()
				+ bounds.getZsize() * bounds.getZsize());
	}

	private @Nullable Vec3 supportSample() {
		return topSupport == null ? null : worldRopePoint(topSupport, supportLocalPoint);
	}

	public void sleepPhysics() {
		if (physicsSleeping || rest == null) {
			return;
		}
		Entity anchor = entityGlue == null ? null : entityGlue.lastAnchor;
		rest.markSleeping(position(), rotation, anchor == null ? null : ropeAnchorPoint(anchor), supportSample());
		sleepSupportBounds = topSupport == null ? null : topSupport.getBoundingBox();
		setDeltaMovement(Vec3.ZERO);
		freezePhysicsRotation();
		hasImpulse = true;
		physicsSleeping = true;
		if (topSupport instanceof PhysicsPropEntity prop) {
			if (prop.sleepingRiders == null) {
				prop.sleepingRiders = new HashSet<>();
			}
			prop.sleepingRiders.add(this);
		}
		EntityMotion.trackSleeping(this);
	}

	public boolean validatePhysicsSleep() {
		if (!physicsSleeping) {
			return false;
		}
		Entity anchor = entityGlue == null ? null : entityGlue.lastAnchor;
		if (anchor != null && !(anchor instanceof PhysicsPropEntity prop && prop.isPhysicsSleeping())) {
			previousRopeAnchorPoint(anchor);
		}
		if (!sleepStillValid(anchor)) {
			wakePhysics();
		}
		return physicsSleeping;
	}

	private boolean sleepStillValid(@Nullable Entity anchor) {
		if (rest == null || !respondsToPhysics()) return false;
		if (entityGlue != null && (anchor == null || !anchor.isAlive())) return false;
		if (topSupport != null && (!canStandOn(topSupport) || !sameSupportSize(topSupport.getBoundingBox()))) return false;

		Vec3 anchorPoint = anchor == null ? null : ropeAnchorPoint(anchor);
		return !rest.hasDrifted(position(), rotation, rotationRadius(), anchorPoint, supportSample())
				&& rest.blocksUnchanged(level());
	}

	private boolean sameSupportSize(AABB current) {
		return sleepSupportBounds != null
				&& Math.abs(current.getXsize() - sleepSupportBounds.getXsize()) <= PropRestState.TOLERANCE
				&& Math.abs(current.getYsize() - sleepSupportBounds.getYsize()) <= PropRestState.TOLERANCE
				&& Math.abs(current.getZsize() - sleepSupportBounds.getZsize()) <= PropRestState.TOLERANCE;
	}

	@Override
	public void onRemovedFromLevel() {
		clientMotion = null;
		wakePhysics();
		super.onRemovedFromLevel();
	}

	double ropeGravity() {
		return getPhysicsGravity();
	}

	double ropeBreakLength() {
		return getMaxGlueStretch();
	}

	void applyRopeState(
			Vec3 position,
			Quaternionf orientation,
			Vec3 velocity,
			Vec3 angularDegrees,
			boolean grounded) {
		Vec3 movement = position.subtract(position());
		OrientedBox previousBox = supportsPropTop() && movement.lengthSqr() > 1.0E-10
				? EntityContactBoxes.at(this) : null;
		boolean rotationChanged = !rotation.equals(orientation);
		rotation.set(orientation);
		setPos(position.x, position.y, position.z);
		boolean velocityChanged = getDeltaMovement().distanceToSqr(velocity) > 1.0E-8;
		setDeltaMovement(velocity);
		setAngularVelocity((float) angularDegrees.x, (float) angularDegrees.y, (float) angularDegrees.z);
		setOnGround(grounded);
		setAirborne(!grounded);
		if (rotationChanged) {
			syncContactRotation();
		}
		if (velocityChanged) {
			hasImpulse = true;
			hurtMarked = true;
		}
		if (previousBox != null) {
			carryTopEntities(previousBox, movement);
		}
	}

	/**
	 * 在世界坐标指定的点施加冲量。线速度以格每刻计，角度在内部用弧度表示。
	 */
	public void applyImpulseAt(Vec3 worldPoint, Vec3 impulse) {
		if (!respondsToPhysics() || !(level() instanceof ServerLevel) || !finite(worldPoint)
				|| !finite(impulse) || impulse.lengthSqr() == 0.0) {
			return;
		}
		OrientedBox shape = EntityContactBoxes.at(this);
		BodyMass mass = new BodyMass(shape, physicsMaterial());
		Vec3 torque = worldPoint.subtract(mass.center).cross(impulse);
		applyLinearImpulse(impulse.scale(mass.inverseMass));
		addSpin(mass.angularResponse(shape, torque).scale(180.0 / Math.PI));
	}

	public double estimatedTravel() {
		double speed = getDeltaMovement().length();
		return force == Vec3.ZERO ? speed : speed + force.length() * massProperties().inverseMass;
	}

	public BodyMass massProperties() {
		return new BodyMass(EntityContactBoxes.at(this), physicsMaterial());
	}

	public Vec3 velocityAt(Vec3 worldPoint) {
		Vec3 arm = worldPoint.subtract(massProperties().center);
		return getDeltaMovement().add(angularVelocity().scale(Math.PI / 180.0).cross(arm));
	}

	/**
	 * 施加的力只在当前模拟刻内累积。持续施力时，每刻调用一次。
	 */
	public void applyForceAt(Vec3 worldPoint, Vec3 appliedForce) {
		if (!(level() instanceof ServerLevel) || !respondsToPhysics() || !finite(worldPoint)
				|| !finite(appliedForce) || appliedForce.lengthSqr() == 0) {
			return;
		}
		wakePhysics();
		force = force.add(appliedForce);
		torque = torque.add(worldPoint.subtract(massProperties().center).cross(appliedForce));
	}

	public void applyTorque(Vec3 appliedTorque) {
		if (!(level() instanceof ServerLevel) || !respondsToPhysics()
				|| !finite(appliedTorque) || appliedTorque.lengthSqr() == 0) {
			return;
		}
		wakePhysics();
		torque = torque.add(appliedTorque);
	}

	Vec3 takeForce() {
		Vec3 total = force;
		force = Vec3.ZERO;
		return total;
	}

	Vec3 takeTorque() {
		Vec3 total = torque;
		torque = Vec3.ZERO;
		return total;
	}

	void finishRopeContactTick(
			Vec3 incomingVelocity,
			boolean horizontalContact,
			boolean verticalContact,
			double groundClosingSpeed,
			double wallClosingSpeed) {
		horizontalCollision = horizontalContact;
		verticalCollision = verticalContact;
		boolean hitGround = groundClosingSpeed > GROUND_IMPACT_SPEED_Y;
		boolean hitWall = wallClosingSpeed > 0.04;
		if (hitGround || hitWall) {
			syncContactRotation();
			hurtMarked = true;
			onPhysicsImpact(incomingVelocity, getDeltaMovement(), hitGround, hitWall);
		}
	}

	void notifyRopePropContact(PhysicsPropEntity other, Vec3 incomingVelocity, double closingSpeed) {
		if (closingSpeed > GROUND_IMPACT_SPEED_Y
				&& isAlive()
				&& other.isAlive()
				&& other.level() == level()
				&& !dependsOnGlueAnchor(other)
				&& !other.dependsOnGlueAnchor(this)) {
			onPropContact(other, incomingVelocity);
		}
	}

	private boolean dependsOnGlueAnchor(Entity other) {
		return isGluedTo(other)
				|| (entityGlue != null
				&& level() instanceof ServerLevel server
				&& dependsOn(server.getEntity(entityGlue.anchorId), other, server));
	}

	public @Nullable Entity resolveRopeAnchor(ServerLevel server) {
		EntityGlueAnchor glue = entityGlue;
		if (glue == null || level() != server || isRemoved()) {
			return null;
		}
		Entity anchor = server.getEntity(glue.anchorId);
		Entity previousAnchor = glue.lastAnchor;
		if (isPassenger()
				|| (previousAnchor != null
				&& (previousAnchor.level() != server
				|| previousAnchor.getRemovalReason() == RemovalReason.CHANGED_DIMENSION
				|| (previousAnchor.getRemovalReason() != null
				&& previousAnchor.getRemovalReason().shouldDestroy())))) {
			detachGlue();
			return null;
		}
		if (anchor == null) {
			glue.lastAnchor = null;
			glue.sampledAnchorPoint = null;
			long gameTime = server.getGameTime();
			if (!server.areEntitiesLoaded(glue.lastAnchorChunk)) {
				glue.missingSince = Long.MIN_VALUE;
			} else {
				if (glue.missingSince == Long.MIN_VALUE) {
					glue.missingSince = gameTime;
				} else {
				if (gameTime - glue.missingSince >= 2L) {
						detachGlue();
					}
			}
			}
			return null;
		}
		if (!anchor.isAlive() || anchor.level() != server || dependsOn(anchor, this, server)) {
			detachGlue();
			return null;
		}
		glue.lastAnchor = anchor;
		glue.lastAnchorChunk = anchor.chunkPosition().toLong();
		glue.missingSince = Long.MIN_VALUE;
		return anchor;
	}

	boolean onGroundContact() {
		return onGroundContact(getBoundingBox());
	}

	protected boolean onGroundContact(AABB bounds) {
		return false;
	}

	protected double getPhysicsGravity() {
		return 0.05;
	}

	protected double getAirDrag() {
		return 0.985;
	}

	public PhysicsMaterial physicsMaterial() {
		return PhysicsMaterial.DEFAULT;
	}

	protected double getBounceRestitution() {
		return physicsMaterial().restitution();
	}

	protected double getTangentDamping() {
		return 0.72;
	}

	protected double getGroundFriction() {
		return 0.62;
	}

	protected boolean shouldSimulatePhysics() {
		return true;
	}

	protected boolean skipsFreePropPhysics() {
		return false;
	}

	protected double getFloatingWaveOffset() {
		return 0.0;
	}

	protected void onPhysicsImpact(Vec3 oldVel, Vec3 newVel, boolean hitGround, boolean hitWall) {
	}

	protected void onPropContact(PhysicsPropEntity other, Vec3 velocity) {
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean canBeCollidedWith() {
		return false;
	}

	public boolean participatesInObbContact() {
		return !isRemoved();
	}

	public boolean ignoresLaunchContact(Entity other) {
		return false;
	}

	@Override
	public boolean canCollideWith(Entity other) {
		if (ignoresLaunchContact(other)) {
			return false;
		}
		return (other.canBeCollidedWith() || other.isPushable()) && !isPassengerOfSameVehicle(other);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		Vec3 target = new Vec3(x, y, z);
		if (position().distanceToSqr(target) > ClientMotion.SNAP_DISTANCE_SQUARED) {
			clientMotion = null;
			setPos(target);
			setOldPosAndRot();
			return;
		}
		clientMotionState().receive(target, tickCount, steps);
	}

	@Override
	public void lerpMotion(double x, double y, double z) {
		super.lerpMotion(x, y, z);
		ClientMotion motion = clientMotionState();
		motion.velocity = getDeltaMovement();
		motion.velocityTick = tickCount;
	}

	private ClientMotion clientMotionState() {
		if (clientMotion == null || !clientMotion.active() && !clientMotion.target.equals(position())) {
			clientMotion = new ClientMotion(position());
		}
		return clientMotion;
	}

	@Override
	public double lerpTargetX() {
		return clientMotion == null || !clientMotion.active() ? getX() : clientMotion.target.x;
	}

	@Override
	public double lerpTargetY() {
		return clientMotion == null || !clientMotion.active() ? getY() : clientMotion.target.y;
	}

	@Override
	public double lerpTargetZ() {
		return clientMotion == null || !clientMotion.active() ? getZ() : clientMotion.target.z;
	}

	@Override
	public boolean applyBlastImpulse(BlastField field, float upwardScale, float spinScale) {
		long now = level().getGameTime();
		if (level().isClientSide() || isRemoved() || isRigidlyAttached() || now - lastBlastTick <= 1L) {
			return false;
		}
		lastBlastTick = now;
		wakePhysics();
		setTopSupport(null);
		Vec3 velocity = field.impulse(getBoundingBox(), upwardScale);
		Vec3 angular = field.spin(velocity, spinScale);
		setDeltaMovement(velocity);
		setAngularVelocity((float) angular.x, (float) angular.y, (float) angular.z);
		setOnGround(false);
		setAirborne(true);
		this.hasImpulse = true;
		this.hurtMarked = true;
		syncContactRotation();
		return true;
	}

	@Override
	public void tick() {
		super.tick();
		tickPhysics();
		if (!(level() instanceof ServerLevel server) || !PropTicks.afterMotion(server, this, this::afterPhysicsTick)) {
			afterPhysicsTick();
		}
	}

	protected void afterPhysicsTick() {
	}

	private void tickPhysics() {
		previousRotation.set(rotation);
		if (level().isClientSide) {
			tickClientMotion();
			return;
		}
		if (level() instanceof ServerLevel server && deferServerMotion(server)) return;

		tickFreePhysics();
		if (!rotation.equals(previousRotation) || hasSpin(getAngVelX(), getAngVelY(), getAngVelZ())) {
			syncContactRotation();
		}
		refreshContactBoundingBox();
	}

	private void tickClientMotion() {
		tickClientRotation();
		ClientMotion motion = clientMotion;
		if (motion == null || !motion.active()) {
			refreshContactBoundingBox();
			return;
		}

		Vec3 start = motion.offset == Vec3.ZERO ? position() : position().subtract(motion.offset);
		Vec3 next = motion.advance(start);
		motion.offset = clientPrediction(motion, next);
		OrientedBox support = supportsPropTop() && start.distanceToSqr(next) > 1.0E-10
				? EntityContactBoxes.at(this, start, 1.0F) : null;
		setPos(motion.offset == Vec3.ZERO ? next : next.add(motion.offset));
		if (support != null) {
			carryTopEntities(support, next.subtract(start));
		}
	}

	private Vec3 clientPrediction(ClientMotion motion, Vec3 next) {
		if (!canPredictFlight()) {
			motion.recovery = 0;
			return Vec3.ZERO;
		}
		Vec3 lead = motion.predict(getAirDrag(), isNoGravity() ? 0.0 : getPhysicsGravity());
		if (lead.lengthSqr() < 1.0E-10) return Vec3.ZERO;

		AABB bounds = EntityContactBoxes.bounds(this).move(next.subtract(position()));
		AABB sweep = bounds.expandTowards(lead);
		if (!predictionChunksLoaded(sweep)) return Vec3.ZERO;

		return Entity.collideBoundingBox(this, lead, bounds, level(), level().getEntityCollisions(this, sweep));
	}

	private boolean predictionChunksLoaded(AABB sweep) {
		var chunks = level().getChunkSource();
		int maxX = Mth.floor(sweep.maxX) >> 4;
		int maxZ = Mth.floor(sweep.maxZ) >> 4;
		for (int x = Mth.floor(sweep.minX) >> 4; x <= maxX; x++) {
			for (int z = Mth.floor(sweep.minZ) >> 4; z <= maxZ; z++) {
				if (!chunks.hasChunk(x, z)) return false;
			}
		}
		return true;
	}

	private boolean canPredictFlight() {
		boolean free = isAirborne() && !onGround() && !isGlued() && entityData.get(CONTACT_SUPPORT).isEmpty();
		if (!free || isVehicle() || noPhysics) return false;

		return !isInWaterOrBubble() && !isInLava() && respondsToPhysics();
	}

	private boolean deferServerMotion(ServerLevel server) {
		if (!respondsToPhysics()) {
			force = torque = Vec3.ZERO;
		}
		updateAnchor(server);
		if (isRigidlyAttached()) {
			followFixedAnchor();
			if (entityGlue != null) {
				PropTicks.deferFixed(server, this);
			}
			return true;
		}
		if (usesRopeSolver() || shouldJoinIsland()) {
			if (!ropeMovable()) {
				wakePhysics();
				return true;
			}
			if (isGlued()) {
				setTopSupport(null);
			}
			PropTicks.defer(server, this);
			return true;
		}
		if (!validatePhysicsSleep()) return false;

		skippedFreeTick = server.getGameTime();
		return true;
	}

	private void updateAnchor(ServerLevel server) {
		if (entityGlue != null) {
			resolveRopeAnchor(server);
			return;
		}
		if (glueBlock == null) return;

		if (isPassenger() || server.hasChunkAt(glueBlock) && !hasGlueSurface(server, glueBlock, glueHitPoint, glueFace)) {
			detachGlue();
		}
	}

	@Override
	public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (!level().isClientSide) {
			return;
		}
		if (CONTACT_ROTATION.equals(accessor)) {
			clientRotationTarget.set(entityData.get(CONTACT_ROTATION));
			if (!clientRotationAnchored) {
				rotation.set(clientRotationTarget);
				previousRotation.set(clientRotationTarget);
				clientRotationAnchored = true;
				refreshContactBoundingBox();
			} else {
				correctingClientRotation = true;
			}
		}
	}

	private void tickClientRotation() {
		if (!clientRotationAnchored) {
			return;
		}
		if (!skipsFreePropPhysics() && shouldSimulatePhysics()) {
			float angX = getAngVelX();
			float angY = getAngVelY();
			float angZ = getAngVelZ();
			if (hasSpin(angX, angY, angZ)) {
				Quaternionf stepRotation = PropPoseUtil.fromDegrees(angX, angY, angZ);
				rotation.premul(stepRotation).normalize();
				if (correctingClientRotation) {
					clientRotationTarget.premul(stepRotation).normalize();
				}
			}
		}
		if (correctingClientRotation) {
			if (Math.abs(rotation.dot(clientRotationTarget)) >= CLIENT_ROTATION_CONVERGED_DOT) {
				rotation.set(clientRotationTarget);
				correctingClientRotation = false;
			} else {
				rotation.slerp(clientRotationTarget, CLIENT_ROTATION_CORRECTION).normalize();
			}
		}
	}

	private void syncContactRotation() {
		entityData.set(CONTACT_ROTATION, new Quaternionf(rotation), true);
	}

	private boolean shouldJoinIsland() {
		if (!isAddedToLevel() || !respondsToPhysics() || sticksOnContact()) {
			return false;
		}
		if (topSupport != null && !(topSupport instanceof PhysicsPropEntity)) {
			return false;
		}
		double bottom = getBoundingBox().minY;
		double fall = Math.min(0.0, getDeltaMovement().y - getPhysicsGravity());
		return !Double.isFinite(fluidSurface(bottom)) && (fall == 0.0 || !Double.isFinite(fluidSurface(bottom + fall)));
	}

	private boolean respondsToPhysics() {
		return !isRigidlyAttached() && isAlive() && !isRemoved() && !isPassenger() && !skipsFreePropPhysics() && shouldSimulatePhysics();
	}

	private Vec3 angularVelocity() {
		return new Vec3(getAngVelX(), getAngVelY(), getAngVelZ());
	}

	private void addSpin(Vec3 delta) {
		if (delta.lengthSqr() > 1.0E-8) {
			setAngularVelocity(clampAngularSpeed((float) (getAngVelX() + delta.x)),
					clampAngularSpeed((float) (getAngVelY() + delta.y)),
					clampAngularSpeed((float) (getAngVelZ() + delta.z)));
		}
	}

	private void applyLinearImpulse(Vec3 impulse) {
		if (impulse.lengthSqr() <= 1.0E-8) {
			return;
		}
		setDeltaMovement(getDeltaMovement().add(impulse));
		hasImpulse = true;
		hurtMarked = true;
		if (impulse.y > 0.01) {
			setTopSupport(null);
			setOnGround(false);
			setAirborne(true);
		}
	}

	void advanceRotation(float angX, float angY, float angZ) {
		if (hasSpin(angX, angY, angZ)) {
			rotation.premul(PropPoseUtil.fromDegrees(angX, angY, angZ)).normalize();
			refreshContactBoundingBox();
		}
	}

	private void tickFreePhysics() {
		if (skipsFreePropPhysics() || !shouldSimulatePhysics()) {
			return;
		}
		if (force != Vec3.ZERO || torque != Vec3.ZERO) {
			OrientedBox shape = EntityContactBoxes.at(this);
			BodyMass mass = new BodyMass(shape, physicsMaterial());
			applyLinearImpulse(takeForce().scale(mass.inverseMass));
			addSpin(mass.angularResponse(shape, takeTorque()).scale(180.0 / Math.PI));
		}
		boolean sticky = sticksOnContact();
		if (!sticky) {
			pushNearbyEntities();
		}
		float angX = getAngVelX();
		float angY = getAngVelY();
		float angZ = getAngVelZ();
		if (topSupport != null
				&& (isAirborne()
				|| getDeltaMovement().lengthSqr() >= 1.0E-4
				|| !followTopSupport(topSupport))) {
			setTopSupport(null);
		}
		OrientedBox currentObb = EntityContactBoxes.at(this);
		double currentBottom = currentObb.bounds().minY;
		double currentFluidSurface = fluidSurface(currentBottom);
		if (!sticky && !Double.isFinite(currentFluidSurface) && !hasSpin(angX, angY, angZ)
				&& restOnSupport(currentObb)) return;

		Vec3 prevPos = position();
		Vec3 prevVel = getDeltaMovement();
		double drag = getAirDrag();
		double vx = prevVel.x * drag;
		double vy = prevVel.y - (isNoGravity() ? 0.0 : getPhysicsGravity());
		double vz = prevVel.z * drag;

		double surface = vy < 0 ? Math.max(currentFluidSurface, fluidSurface(currentBottom + vy)) : currentFluidSurface;
		if (Double.isFinite(surface)) {
			double targetBottom = surface + getFloatingWaveOffset();
			if (currentBottom + vy <= targetBottom || (currentBottom <= surface + 0.12 && vy <= 0.12)) {
				double floatMoveY = Mth.clamp(targetBottom - currentBottom, -0.08, 0.2);
				vx *= 0.8;
				vz *= 0.8;
				stepFloatingPhysics(vx, floatMoveY, vz, angX, angY, angZ);
				if (supportsPropTop()) {
					carryAfterMove(currentObb, prevPos);
				}
				return;
			}
		}
		FreeMotion motion = new FreeMotion(new Vec3(vx, vy, vz), new Vec3(angX, angY, angZ),
				getBounceRestitution(), getTangentDamping(), getGroundFriction());
		motion.integrate(this, currentObb);
		if (isRemoved() || isRigidlyAttached()) {
			return;
		}
		resolveFreeMotion(motion, currentObb, prevPos, prevVel);
	}

	private boolean restOnSupport(OrientedBox box) {
		if (isAirborne() || getDeltaMovement().lengthSqr() >= 1.0E-4 || !isInStaticEquilibrium(box)) return false;

		Entity support = findSupportEntity();
		if (!onGround() && support == null) return false;

		if (support != topSupport) {
			setTopSupport(support);
		}
		if (support == null && !hasBlockSupport(box)) return false;

		if (canSleepAfterMotion(true, 0.0)) {
			sleepPhysics();
		}
		return true;
	}

	private void resolveFreeMotion(FreeMotion motion, OrientedBox currentObb, Vec3 prevPos, Vec3 prevVel) {
		boolean grounded = resolveLanding(motion, prevPos.y);
		horizontalCollision = motion.hitWall;
		verticalCollision = grounded || motion.hitCeiling;
		setOnGround(grounded);
		if (grounded) {
			motion.settle();
			if (motion.velocity.horizontalDistanceSqr() == 0.0 && motion.spin.lengthSqr() < SLEEP_SPIN_SQR
					&& isInStaticEquilibrium(EntityContactBoxes.at(this))) {
				motion.spin = Vec3.ZERO;
				setAirborne(false);
			}
		}
		setDeltaMovement(motion.velocity);
		setAngularVelocity((float) motion.spin.x, (float) motion.spin.y, (float) motion.spin.z);
		if (supportsPropTop()) {
			carryAfterMove(currentObb, prevPos);
		}
		if (motion.hitGround || motion.hitWall) {
			syncContactRotation();
			hurtMarked = true;
			onPhysicsImpact(prevVel, getDeltaMovement(), motion.hitGround, motion.hitWall);
		}
	}

	private boolean resolveLanding(FreeMotion motion, double startY) {
		if (motion.supported && hasBlockSupport(EntityContactBoxes.at(this))) {
			setTopSupport(null);
			return true;
		}
		if (motion.velocity.y > 0.0) return false;

		Entity support = landOnEntity(startY);
		if (support == null) return false;

		double closing = Math.max(0.0, support.getDeltaMovement().y - motion.velocity.y);
		Vec3 torque = computeContactTorqueDeg(EntityContactBoxes.at(this), new Vec3(0.0, 1.0, 0.0),
				getPhysicsGravity() + closing * IMPACT_IMPULSE_FACTOR);
		motion.torque(torque.x, torque.y, torque.z);
		motion.land(closing, support instanceof PhysicsPropEntity ? PROP_RESTITUTION : getBounceRestitution());
		if (!motion.supported) {
			setTopSupport(null);
		}
		return motion.supported;
	}

	private void carryAfterMove(OrientedBox previous, Vec3 start) {
		Vec3 delta = position().subtract(start);
		if (delta.lengthSqr() > 1.0E-10) {
			carryTopEntities(previous, delta);
		}
	}

	private void stepFloatingPhysics(double vx, double moveY, double vz, float angX, float angY, float angZ) {
		FreeMotion motion = new FreeMotion(new Vec3(vx, moveY, vz), new Vec3(angX, angY, angZ).scale(0.5),
				getBounceRestitution(), getTangentDamping(), getGroundFriction());
		motion.integrate(this, EntityContactBoxes.at(this));
		if (isRemoved() || isRigidlyAttached()) {
			return;
		}
		setAirborne(false);
		setOnGround(false);
		setTopSupport(null);
		setDeltaMovement(motion.velocity.x, 0.0, motion.velocity.z);
		Vec3 spin = motion.spin.scale(1.3);
		if (spin.lengthSqr() < 0.025) {
			spin = Vec3.ZERO;
		}
		setAngularVelocity((float) spin.x, (float) spin.y, (float) spin.z);
	}

	Vec3 computeContactTorqueDeg(OrientedBox obb, Vec3 normal, double normalImpulse) {
		if (normalImpulse <= 1.0E-6) {
			return Vec3.ZERO;
		}
		Vec3 contactPoint = obb.deepestContactPoint(normal);
		Vec3 lever = contactPoint.subtract(obb.center());
		Vec3 torque = lever.cross(normal.scale(normalImpulse));
		Vec3 half = obb.halfExtents();
		double inertia = Math.max(0.02, (half.x * half.x + half.y * half.y + half.z * half.z) / 3.0);
		double scale = Math.toDegrees(CONTACT_TORQUE_SCALE / inertia);
		return torque.scale(scale);
	}

	protected @Nullable TagKey<Fluid> floatingFluid() {
		return null;
	}

	private double fluidSurface(double bottom) {
		TagKey<Fluid> fluid = floatingFluid();
		if (fluid == null) {
			return Double.NEGATIVE_INFINITY;
		}
		BlockPos pos = BlockPos.containing(getX(), bottom - 0.06, getZ());
		if (!level().hasChunkAt(pos)) {
			return Double.NEGATIVE_INFINITY;
		}
		FluidState state = level().getFluidState(pos);
		if (!state.is(fluid)) {
			return Double.NEGATIVE_INFINITY;
		}
		BlockPos above = pos.above();
		return level().getFluidState(above).is(fluid) ? pos.getY() + 1.0 : pos.getY() + state.getHeight(level(), pos);
	}

	public boolean hasTopSupport(Entity entity) {
		return level().isClientSide ? entityData.get(CONTACT_SUPPORT).filter(entity.getUUID()::equals).isPresent()
				: topSupport == entity;
	}

	protected @Nullable Entity topSupport() {
		return topSupport;
	}

	public void setTopSupport(@Nullable Entity entity) {
		if (topSupport == entity || (entity != null && (isGlued() || !canStandOn(entity)))) {
			return;
		}
		wakePhysics();
		topSupport = entity;
		supportLocalPoint = entity == null ? Vec3.ZERO : localRopePoint(entity, position());
		lastSupportPosition = entity == null ? Vec3.ZERO : entity.position();
		entityData.set(CONTACT_SUPPORT, entity == null ? Optional.empty() : Optional.of(entity.getUUID()));
	}

	public boolean followTopSupport(Entity support) {
		if (topSupport != support || !canStandOn(support)
				|| getDeltaMovement().lengthSqr() >= 1.0E-4) {
			return false;
		}
		Vec3 delta = support.position().subtract(lastSupportPosition);
		OrientedBox ownShape = EntityContactBoxes.at(this);
		OrientedBox supportShape = EntityContactBoxes.at(support);
		AABB own = ownShape.bounds();
		AABB surface = supportShape.bounds();
		AABB previous = surface.move(delta.scale(-1.0));
		if (support instanceof PhysicsPropEntity || ownShape.isHollow() || supportShape.isHollow()) {
			OrientedBox previousSupport = supportShape.move(delta.scale(-1.0));
			Vec3 rise = new Vec3(0.0, SUPPORT_REACH, 0.0);
			if (!Double.isFinite(supportFraction(ownShape.move(rise), previousSupport, rise.scale(-2.0), rise.y))) {
				return false;
			}
		} else {
			if (Math.abs(own.minY - previous.maxY) > SUPPORT_REACH
					|| overlapsFootprint(own, previous) || overlapsFootprint(own, surface)) {
				return false;
			}
		}
		if (delta.lengthSqr() > 1.0E-10) {
			Vec3 origin = position();
			Vec3 destination = origin.add(delta);
			if (!level().hasChunkAt(BlockPos.containing(destination))) {
				return false;
			}
			lastSupportPosition = support.position();
			move(MoverType.SELF, delta);
			Vec3 actualMovement = position().subtract(origin);
			if (supportsPropTop() && actualMovement.lengthSqr() > 1.0E-10) {
				carryTopEntities(ownShape, actualMovement);
			}
			if (position().distanceToSqr(destination) > 1.0E-8) {
				return false;
			}
		}
		lastSupportPosition = support.position();
		return true;
	}

	protected boolean supportsPropTop() {
		return participatesInObbContact();
	}

	private boolean canStandOn(Entity entity) {
		return entity != this && !ignoresLaunchContact(entity)
				&& entity.level() == level()
				&& entity.isAlive()
				&& !isPassengerOfSameVehicle(entity)
				&& (entity instanceof PrimedTnt
				|| (entity instanceof PhysicsPropEntity prop ? prop.supportsPropTop() : entity.canBeCollidedWith()))
				&& (!(entity instanceof PhysicsPropEntity prop)
				|| !(level() instanceof ServerLevel server)
				|| !dependsOn(prop, this, server));
	}

	private void carryTopEntities(OrientedBox prevObb, Vec3 delta) {
		if (EntityMovementContacts.yieldsToOrdinaryEntities(this) || level().isClientSide && isGlued()) {
			return;
		}
		AABB prevBounds = prevObb.bounds();
		AABB search = prevBounds.inflate(0.15, 0.25, 0.15);
		List<Entity> candidates = level().getEntities(this, search,
				entity -> !(entity instanceof PhysicsPropEntity || entity instanceof ISegmentedBody) && !hasTopSupport(entity)
						&& entity.isAlive() && !entity.isSpectator() && !entity.isPassenger()
						&& !isPassengerOfSameVehicle(entity));
		for (Entity rider : candidates) {
			AABB riderBox = rider.getBoundingBox();
			if (riderBox.minY < prevBounds.minY || rider instanceof Player && !rider.onGround() && rider.getDeltaMovement().y > 0.0) {
				continue;
			}
			OrientedBox probe = OrientedBox.fromAabb(riderBox.move(0.0, -CARRY_PROBE_DEPTH, 0.0));
			Vec3 mtv = probe.minimumTranslationVector(prevObb);
			if (mtv != null && mtv.y > UPWARD_NORMAL_RATIO * mtv.length() && !dependsOnGlueAnchor(rider)) {
				rider.move(MoverType.SELF, delta);
				if (delta.y < 0.0) {
					rider.resetFallDistance();
				}
			}
		}
	}

	private void pushNearbyEntities() {
		if (glueBlock != null || isPassenger() || !participatesInObbContact()) {
			return;
		}
		List<Entity> nearby = level().getEntities(this, getBoundingBox().inflate(EntityContactBoxes.BROAD_PHASE_MARGIN),
				entity -> !(entity instanceof ISegmentedBody) && entity.isAlive() && !entity.isSpectator() && !isPassengerOfSameVehicle(entity));
		for (Entity other : nearby) {
			PhysicsPropEntity prop = other instanceof PhysicsPropEntity otherProp ? otherProp : null;
			boolean movable = prop != null && prop.glueBlock == null && prop.respondsToPhysics();
			if (ignoresLaunchContact(other) || hasTopSupport(other)
					|| (prop != null
					&& (prop.hasTopSupport(this)
					|| !prop.participatesInObbContact()))
					|| (prop != null
					&& level() instanceof ServerLevel
					&& prop.usesRopeSolver()
					&& prop.respondsToPhysics())
					|| (movable && getId() > other.getId())) {
				continue;
			}
			OrientedBox contactBox = EntityContactBoxes.at(this);
			OrientedBox otherContact = EntityContactBoxes.at(other);
			if (!contactBox.bounds().intersects(otherContact.bounds())) {
				continue;
			}
			Vec3 mtv = contactBox.minimumTranslationVector(otherContact);
			if (mtv == null || mtv.lengthSqr() < 1.0E-14 || dependsOnGlueAnchor(other)
					|| (prop != null && prop.dependsOnGlueAnchor(this))) {
				continue;
			}
			Vec3 normal = mtv.normalize();
			boolean sideContact = Math.abs(normal.y) <= UPWARD_NORMAL_RATIO;
			if (prop == null && !sideContact && !(EntityMovementContacts.yieldsToOrdinaryEntities(this)
					&& EntityMovementContacts.canCollide(this, other))) {
				continue;
			}
			if (prop != null && !sideContact && defersToFreeLanding(prop, mtv)) {
				continue;
			}
			if (prop != null && sideContact) {
				onPropContact(prop, getDeltaMovement());
				if (movable && !isRemoved() && !prop.isRemoved()) {
					prop.onPropContact(this, prop.getDeltaMovement());
				}
				if (!respondsToPhysics() || glueBlock != null) {
					return;
				}
				if (!prop.isAlive() || dependsOnGlueAnchor(prop) || prop.dependsOnGlueAnchor(this)) {
					continue;
				}
				movable = prop.glueBlock == null && prop.respondsToPhysics();
			}
			if (other instanceof Player && EntityMovementContacts.yieldsToOrdinaryEntities(this)) {
				Vec3 away = contactBox.center().subtract(otherContact.center());
				Vec3 horizontal = new Vec3(away.x, 0.0, away.z);
				if (horizontal.lengthSqr() < 1.0E-8) {
					horizontal = contactVelocity(other).multiply(1.0, 0.0, 1.0);
				}
				if (horizontal.lengthSqr() < 1.0E-8) {
					continue;
				}
				normal = horizontal.normalize();
				mtv = normal.scale(Math.min(0.08, mtv.length()));
			}
			Vec3 separation = limitLength(mtv, MAX_CONTACT_SEPARATION).scale(movable ? 0.5 : 1.0);
			separateContact(separation, contactBox);
			if (movable) {
				prop.separateContact(separation.scale(-1.0), otherContact);
			}
			resolveContactImpulse(other, movable ? prop : null, contactBox, otherContact, normal);
		}
	}

	boolean defersToFreeLanding(PhysicsPropEntity other, Vec3 separation) {
		double vertical = separation.y;
		if (Math.abs(vertical) <= UPWARD_NORMAL_RATIO * separation.length() || Math.abs(vertical) > SUPPORT_REACH) {
			return false;
		}
		PhysicsPropEntity upper = vertical > 0.0 ? this : other;
		PhysicsPropEntity lower = vertical > 0.0 ? other : this;
		if (!upper.respondsToPhysics() || upper.usesRopeSolver() || !upper.canStandOn(lower)) {
			return false;
		}
		Vec3 upperVelocity = upper.getDeltaMovement();
		Vec3 relative = upperVelocity.subtract(lower.getDeltaMovement());
		if (upperVelocity.y > 0.0 || relative.y > 0.0 || relative.y < -SETTLE_SPEED_Y
				|| relative.horizontalDistanceSqr() > SETTLE_SPEED_HORIZ_SQR) {
			return false;
		}
		SurfaceContact contact = upper.findSurfaceContact(SUPPORT_STEP, 0.0);
		return contact != null
				&& contact.entity == lower
				&& contact.lift <= SUPPORT_REACH
				&& upper.canMoveToSurface(contact.lift);
	}

	void separateContact(Vec3 separation, OrientedBox box) {
		for (OrientedBox part : box.parts()) {
			separation = Entity.collideBoundingBox(this, separation, part.bounds(), level(), List.of());
		}
		setPos(position().add(separation));
		refreshContactBoundingBox();
		FreeMotion.separate(this, null);
	}

	private void resolveContactImpulse(
			Entity other,
			@Nullable PhysicsPropEntity movable,
			OrientedBox box,
			OrientedBox otherBox,
			Vec3 normal) {
		Vec3 point = box.sharedContactPoint(otherBox, normal);
		Vec3 lever = point.subtract(box.center());
		Vec3 otherLever = point.subtract(otherBox.center());
		Vec3 relative = getDeltaMovement().subtract(contactVelocity(other))
				.add(angularVelocity().scale(Math.PI / 180.0).cross(lever));
		double inverseInertia = contactInverseInertia(box);
		double otherInverseInertia = 0.0;
		double inverseMass = 1.0;
		if (movable != null) {
			relative = relative.subtract(movable.angularVelocity().scale(Math.PI / 180.0).cross(otherLever));
			otherInverseInertia = contactInverseInertia(otherBox);
			inverseMass += 1.0;
		}
		double closing = relative.dot(normal);
		if (closing >= 0.0) {
			return;
		}
		double normalMass = inverseMass + lever.cross(normal).lengthSqr() * inverseInertia
				+ otherLever.cross(normal).lengthSqr() * otherInverseInertia;
		double restitution = !(other instanceof Player) && -closing > GROUND_IMPACT_SPEED_Y ? PROP_RESTITUTION : 0.0;
		double magnitude = -(1.0 + restitution) * closing / normalMass;
		Vec3 tangent = relative.subtract(normal.scale(closing));
		Vec3 tangentDirection = tangent.normalize();
		double tangentMass = inverseMass + lever.cross(tangentDirection).lengthSqr() * inverseInertia
				+ otherLever.cross(tangentDirection).lengthSqr() * otherInverseInertia;
		Vec3 impulse = normal.scale(magnitude).subtract(limitLength(tangent.scale(1.0 / tangentMass),
				magnitude * PROP_CONTACT_FRICTION));
		applyLinearImpulse(impulse);
		addSpin(limitLength(lever.cross(impulse).scale(Math.toDegrees(inverseInertia)), MAX_CONTACT_TORQUE_DEG));
		if (movable != null) {
			Vec3 opposite = impulse.scale(-1.0);
			movable.applyLinearImpulse(opposite);
			movable.addSpin(limitLength(otherLever.cross(opposite).scale(Math.toDegrees(otherInverseInertia)),
					MAX_CONTACT_TORQUE_DEG));
		}
	}

	@Nullable
	protected Entity findSupportEntity() {
		SurfaceContact support = findSurfaceContact(SUPPORT_STEP, 0.0);
		return support == null || (support.entity instanceof PhysicsPropEntity && support.lift > BLOCK_MTV_SKIN)
				? null : support.entity;
	}

	@Nullable
	private SurfaceContact findSurfaceContact(double raise, double descent) {
		OrientedBox start = EntityContactBoxes.atOffset(this, new Vec3(0.0, raise, 0.0));
		Vec3 down = new Vec3(0.0, -raise - SUPPORT_REACH, 0.0);
		AABB query = start.bounds().expandTowards(down).inflate(EntityContactBoxes.BROAD_PHASE_MARGIN);
		List<Entity> candidates = level().getEntities(this, query, this::canStandOn);
		SurfaceContact nearest = null;
		for (Entity candidate : candidates) {
			OrientedBox target = EntityContactBoxes.at(candidate);
			double hit = candidate instanceof PhysicsPropEntity || start.isHollow() || target.isHollow()
					? supportFraction(start, target, down, raise - descent)
					: start.sweep(target, down);
			if (hit > 0.0 && hit <= 1.0) {
				double lift = raise + down.y * hit;
				if (nearest == null || lift > nearest.lift || (lift == nearest.lift && candidate == topSupport)) {
					nearest = new SurfaceContact(candidate, lift);
				}
			}
		}
		return nearest;
	}

	private @Nullable Entity landOnEntity(double startY) {
		double descent = Math.max(0.0, startY - getY());
		SurfaceContact contact = findSurfaceContact(Math.max(SUPPORT_STEP, descent + SUPPORT_REACH), descent);
		if (contact == null || !canMoveToSurface(contact.lift)) {
			return null;
		}
		setPos(getX(), getY() + contact.lift, getZ());
		setTopSupport(contact.entity);
		return contact.entity;
	}

	private boolean canMoveToSurface(double lift) {
		for (OrientedBox part : EntityContactBoxes.at(this).parts()) {
			AABB path = part.bounds().expandTowards(0.0, lift, 0.0);
			if (level().getBlockCollisions(this, path).iterator().hasNext()) {
				return false;
			}
		}
		return true;
	}

	private boolean hasBlockSupport(OrientedBox box) {
		var support = FreeMotion.sweep(this, box, new Vec3(0.0, -0.05, 0.0));
		return support != null && support.normal().y > UPWARD_NORMAL_RATIO;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		setAngularVelocity(tag.getFloat(ANG_VEL_X_TAG), tag.getFloat(ANG_VEL_Y_TAG), tag.getFloat(ANG_VEL_Z_TAG));
		setAirborne(tag.getBoolean(AIRBORNE_TAG));
		if (tag.contains(ROT_W_TAG)) {
			setPhysicsRotation(new Quaternionf(tag.getFloat(ROT_X_TAG), tag.getFloat(ROT_Y_TAG),
					tag.getFloat(ROT_Z_TAG), tag.getFloat(ROT_W_TAG)));
		}
		fixedRotation = tag.contains(FIXED_ROTATION_TAG)
				? EntityGlueAnchor.readRotation(tag.getCompound(FIXED_ROTATION_TAG)).normalize() : null;
		CompoundTag savedEntityGlue = tag.getCompound(ENTITY_GLUE_TAG);
		if (savedEntityGlue.hasUUID("Anchor")) {
			entityGlue = new EntityGlueAnchor(savedEntityGlue);
			ropeChildLocalPoint = EntityGlueAnchor.readVector(savedEntityGlue.getCompound(CHILD_CONTACT_TAG));
			enableGlue();
		} else {
			if (tag.contains(BLOCK_GLUE_TAG, Tag.TAG_COMPOUND)) {
				CompoundTag glue = tag.getCompound(BLOCK_GLUE_TAG);
				anchorToBlock(BlockPos.of(glue.getLong("Block")),
						new Vec3(glue.getDouble("X"), glue.getDouble("Y"), glue.getDouble("Z")),
						Direction.from3DDataValue(glue.getByte("Face")));
				ropeChildLocalPoint = EntityGlueAnchor.readVector(glue.getCompound(CHILD_CONTACT_TAG));
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putFloat(ANG_VEL_X_TAG, getAngVelX());
		tag.putFloat(ANG_VEL_Y_TAG, getAngVelY());
		tag.putFloat(ANG_VEL_Z_TAG, getAngVelZ());
		tag.putBoolean(AIRBORNE_TAG, isAirborne());
		tag.putFloat(ROT_X_TAG, rotation.x);
		tag.putFloat(ROT_Y_TAG, rotation.y);
		tag.putFloat(ROT_Z_TAG, rotation.z);
		tag.putFloat(ROT_W_TAG, rotation.w);
		if (fixedRotation != null) {
			CompoundTag pose = new CompoundTag();
			pose.putFloat("X", fixedRotation.x);
			pose.putFloat("Y", fixedRotation.y);
			pose.putFloat("Z", fixedRotation.z);
			pose.putFloat("W", fixedRotation.w);
			tag.put(FIXED_ROTATION_TAG, pose);
		}
		if (entityGlue != null) {
			CompoundTag glue = entityGlue.save();
			glue.put(CHILD_CONTACT_TAG, EntityGlueAnchor.saveVector(ropeChildLocalPoint));
			tag.put(ENTITY_GLUE_TAG, glue);
		} else {
			if (glueBlock != null) {
				CompoundTag glue = new CompoundTag();
				glue.putLong("Block", glueBlock.asLong());
				glue.putDouble("X", glueHitPoint.x);
				glue.putDouble("Y", glueHitPoint.y);
				glue.putDouble("Z", glueHitPoint.z);
				glue.putByte("Face", (byte) glueFace.get3DDataValue());
				glue.put(CHILD_CONTACT_TAG, EntityGlueAnchor.saveVector(ropeChildLocalPoint));
				tag.put(BLOCK_GLUE_TAG, glue);
			}
		}
	}

	// 插值只跟随服务端位置。预测偏移单独保存，不参与下一次网络采样或承载位移。
	private static class ClientMotion {
		private static final double SNAP_DISTANCE_SQUARED = 8.0 * 8.0;
		private static final int MAX_SAMPLE_TICKS = 4;
		private static final double MAX_LEAD = 0.5;
		private static final double MIN_SPEED_SQUARED = 1.0E-5;
		private Vec3 target;
		private Vec3 velocity = Vec3.ZERO;
		private Vec3 offset = Vec3.ZERO;
		private int positionTick = -MAX_SAMPLE_TICKS - 1;
		private int velocityTick = -1;
		private int steps;
		private int recovery;

		private ClientMotion(Vec3 position) {
			target = position;
		}

		private boolean active() {
			return steps > 0 || recovery > 0;
		}

		private void receive(Vec3 next, int tick, int duration) {
			// 纯旋转包也会调用 lerpTo，不能用相同的目标刷新预测时限。
			if (next.equals(target)) return;

			int elapsed = tick - positionTick;
			if (velocityTick != tick) {
				velocity = elapsed > 0 && elapsed <= MAX_SAMPLE_TICKS
						? next.subtract(target).scale(1.0 / elapsed) : Vec3.ZERO;
			}
			target = next;
			positionTick = tick;
			steps = Math.max(duration, 3);
			recovery = 0;
		}

		private Vec3 advance(Vec3 start) {
			if (steps == 0) return target;

			int remaining = steps--;
			return remaining == 1 ? target : start.lerp(target, 1.0 / remaining);
		}

		private Vec3 predict(double drag, double gravity) {
			if (recovery > 0) {
				return --recovery == 0 ? Vec3.ZERO : offset.scale(0.5);
			}
			if (velocity.lengthSqr() < MIN_SPEED_SQUARED) {
				return steps == 0 ? Vec3.ZERO : offset.scale((double) steps / (steps + 1));
			}

			Vec3 lead = new Vec3(velocity.x * drag, velocity.y - gravity, velocity.z * drag);
			double length = lead.length();
			if (length > MAX_LEAD) {
				lead = lead.scale(MAX_LEAD / length);
			}
			if (steps == 0) {
				recovery = 2;
			}
			return offset.dot(lead) < 0 ? Vec3.ZERO : offset.lerp(lead, 0.5);
		}
	}

	private record SurfaceContact(Entity entity, double lift) {
	}

	private static class EntityGlueAnchor {
		private final UUID anchorId;
		private final Vec3 localContact;
		private @Nullable Entity lastAnchor;
		private @Nullable Vec3 sampledAnchorPoint;
		private Vec3 previousSample = Vec3.ZERO;
		private long anchorSampleTick = Long.MIN_VALUE;
		private long lastAnchorChunk;
		private long missingSince = Long.MIN_VALUE;

		private EntityGlueAnchor(Entity anchor, Vec3 point) {
			anchorId = anchor.getUUID();
			lastAnchor = anchor;
			lastAnchorChunk = anchor.chunkPosition().toLong();
			localContact = localRopePoint(anchor, point);
		}

		private EntityGlueAnchor(CompoundTag tag) {
			anchorId = tag.getUUID("Anchor");
			lastAnchorChunk = tag.getLong("Chunk");
			localContact = readVector(tag.getCompound("PivotContact"));
		}

		private static Vec3 pivotOffset(Entity entity) {
			return entity instanceof PhysicsPropEntity prop
					? new Vec3(0.0, EntityContactBoxes.pivotY(prop), 0.0) : Vec3.ZERO;
		}

		private static Quaternionf rotationOf(Entity anchor) {
			if (anchor instanceof PhysicsPropEntity prop) {
				return new Quaternionf(prop.rotation);
			}
			return PropPoseUtil.fromDegrees(anchor.getXRot(), -anchor.getYRot(), 0.0F);
		}

		private static Vec3 transform(Quaternionf rotation, Vec3 vector) {
			Vector3f transformed = rotation.transform(vector.toVector3f());
			return new Vec3(transformed.x, transformed.y, transformed.z);
		}

		private static Vec3 readVector(CompoundTag tag) {
			return new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
		}

		private static Quaternionf readRotation(CompoundTag pose) {
			if (!pose.contains("W", Tag.TAG_ANY_NUMERIC)) {
				return new Quaternionf();
			}
			return new Quaternionf(pose.getFloat("X"), pose.getFloat("Y"), pose.getFloat("Z"), pose.getFloat("W"));
		}

		private static CompoundTag saveVector(Vec3 vector) {
			CompoundTag tag = new CompoundTag();
			tag.putDouble("X", vector.x);
			tag.putDouble("Y", vector.y);
			tag.putDouble("Z", vector.z);
			return tag;
		}

		private CompoundTag save() {
			CompoundTag tag = new CompoundTag();
			tag.putUUID("Anchor", anchorId);
			tag.putLong("Chunk", lastAnchorChunk);
			tag.put("PivotContact", saveVector(localContact));
			return tag;
		}
	}
}
