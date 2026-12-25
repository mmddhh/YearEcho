package top.ctnstudio.yearecho.world.entity.physics;

import java.util.UUID;
import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import top.ctnstudio.yearecho.api.physics.PhysicsTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.PropPoseUtil;

import java.util.HashSet;
import java.util.Set;

class EntityGlueAnchor {
	final UUID anchorId;
	final Vec3 localContact;
	private @Nullable Entity lastAnchor;
	private @Nullable Vec3 sampledAnchorPoint;
	private Vec3 previousSample = Vec3.ZERO;
	private long anchorSampleTick = Long.MIN_VALUE;
	private long lastAnchorChunk;
	private long missingSince = Long.MIN_VALUE;

	EntityGlueAnchor(Entity anchor, Vec3 point) {
		anchorId = anchor.getUUID();
		lastAnchor = anchor;
		lastAnchorChunk = PhysicsWorld.chunkKey(anchor);
		localContact = localRopePoint(anchor, point);
	}

	EntityGlueAnchor(CompoundTag tag) {
		anchorId = PhysicsTags.anchorId(tag);
		lastAnchorChunk = PhysicsTags.anchorChunk(tag);
		localContact = readVector(PhysicsTags.contact(tag));
	}

	static Vec3 pivotOffset(Entity entity) {
		return entity instanceof PhysicsPropEntity prop
				? new Vec3(0.0, EntityContactBoxes.pivotY(prop), 0.0) : Vec3.ZERO;
	}

	static Quaternionf rotationOf(Entity anchor) {
		if (anchor instanceof PhysicsPropEntity prop) {
			return prop.copyPhysicsRotation(new Quaternionf());
		}
		return PropPoseUtil.fromDegrees(anchor.getXRot(), -anchor.getYRot(), 0.0F);
	}

	static Vec3 transform(Quaternionf rotation, Vec3 vector) {
		Vector3f transformed = rotation.transform(vector.toVector3f());
		return new Vec3(transformed.x, transformed.y, transformed.z);
	}

	static Vec3 readVector(CompoundTag tag) {
		return new Vec3(PhysicsTags.readDouble(tag, "X"), PhysicsTags.readDouble(tag, "Y"), PhysicsTags.readDouble(tag, "Z"));
	}

	static CompoundTag saveVector(Vec3 vector) {
		CompoundTag tag = new CompoundTag();
		PhysicsTags.writeDouble(tag, "X", vector.x);
		PhysicsTags.writeDouble(tag, "Y", vector.y);
		PhysicsTags.writeDouble(tag, "Z", vector.z);
		return tag;
	}

	CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		PhysicsTags.writeAnchor(tag, anchorId);
		tag.putLong("Chunk", lastAnchorChunk);
		tag.put("PivotContact", saveVector(localContact));
		return tag;
	}

	static Vec3 localRopePoint(Entity entity, Vec3 point) {
		Vec3 pivot = entity.position().add(pivotOffset(entity));
		return transform(rotationOf(entity).conjugate(), point.subtract(pivot));
	}

	static Vec3 worldRopePoint(Entity entity, Vec3 localPoint) {
		Vec3 pivot = entity.position().add(pivotOffset(entity));
		return pivot.add(transform(rotationOf(entity), localPoint));
	}

	@Nullable Entity lastAnchor() {
		return lastAnchor;
	}

	Vec3 sample(Vec3 current, long tick) {
		if (anchorSampleTick != tick) {
			previousSample = sampledAnchorPoint != null && anchorSampleTick == tick - 1
					? sampledAnchorPoint : current;
		}
		sampledAnchorPoint = current;
		anchorSampleTick = tick;
		return previousSample;
	}

	static boolean dependsOn(@Nullable Entity anchor, Entity dependent, ServerLevel server) {
		Set<UUID> visited = new HashSet<>();
		Entity current = anchor;
		while (current != null) {
			if (current == dependent || !visited.add(current.getUUID())) {
				return true;
			}
			Entity vehicle = current.getVehicle();
			if (vehicle != null) {
				current = vehicle;
				continue;
			}
			if (!(current instanceof PhysicsPropEntity prop)) {
				return false;
			}
			UUID id = prop.ropeAnchorId();
			current = id == null ? prop.topSupport() : PhysicsWorld.find(server, id);
		}
		return false;
	}

	@Nullable Entity resolve(PhysicsPropEntity child, ServerLevel server) {
		if (child.isPassenger() || anchorGone(server)) {
			child.detachGlue();
			return null;
		}

		Entity anchor = PhysicsWorld.find(server, anchorId);
		if (anchor == null) {
			missing(child, server);
			return null;
		}
		if (!anchor.isAlive() || anchor.level() != server || dependsOn(anchor, child, server)) {
			child.detachGlue();
			return null;
		}

		lastAnchor = anchor;
		lastAnchorChunk = PhysicsWorld.chunkKey(anchor);
		missingSince = Long.MIN_VALUE;
		return anchor;
	}

	private boolean anchorGone(ServerLevel server) {
		if (lastAnchor == null) {
			return false;
		}

		Entity.RemovalReason reason = lastAnchor.getRemovalReason();
		return lastAnchor.level() != server || reason == Entity.RemovalReason.CHANGED_DIMENSION
				|| reason != null && reason.shouldDestroy();
	}

	private void missing(PhysicsPropEntity child, ServerLevel server) {
		lastAnchor = null;
		sampledAnchorPoint = null;
		if (!PhysicsWorld.entitiesLoaded(server, lastAnchorChunk)) {
			missingSince = Long.MIN_VALUE;
			return;
		}

		long tick = server.getGameTime();
		if (missingSince == Long.MIN_VALUE) {
			missingSince = tick;
			return;
		}
		if (tick - missingSince >= 2L) {
			child.detachGlue();
		}
	}
}
