package top.ctnstudio.yearecho.world.entity.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

class FreeMotion {
	private static final int MAX_STEPS = 24;
	private static final int CONTACT_PASSES = 5;
	private static final double SKIN = 1.0E-5;
	private static final double MIN_BOUNCE = 0.04;
	private static final double SPIN_DAMPING = 0.72;
	private final double restitution;
	private final double tangentDamping;
	private final double friction;
	Vec3 velocity;
	Vec3 spin;
	boolean hitGround;
	boolean hitWall;
	boolean hitCeiling;
	boolean supported;
	private boolean frictionApplied;

	FreeMotion(Vec3 velocity, Vec3 spin, double restitution, double tangentDamping, double friction) {
		this.velocity = velocity;
		this.spin = spin;
		this.restitution = restitution;
		this.tangentDamping = tangentDamping;
		this.friction = friction;
	}

	static @Nullable OrientedBox.Impact sweep(PhysicsPropEntity body, OrientedBox box, Vec3 travel) {
		var bounds = box.bounds().expandTowards(travel).inflate(SKIN);
		OrientedBox.Impact first = null;
		for (var shape : PhysicsWorld.blocks(body.level(), body, bounds)) {
			for (var obstacle : shape.toAabbs()) {
				if (!bounds.intersects(obstacle)) {
					continue;
				}
				var impact = box.firstImpact(OrientedBox.fromAabb(obstacle), travel);
				if (impact != null && (first == null || impact.time() < first.time())) {
					first = impact;
				}
			}
		}
		return first;
	}

	static void separate(PhysicsPropEntity body, @Nullable FreeMotion motion) {
		separate(body, EntityContactBoxes.at(body), motion);
	}

	private static void separate(PhysicsPropEntity body, OrientedBox initial, @Nullable FreeMotion motion) {
		for (int pass = 0; pass < CONTACT_PASSES; pass++) {
			OrientedBox box = pass == 0 ? initial : EntityContactBoxes.at(body);
			Vec3 correction = deepestPenetration(body, box);
			if (correction.lengthSqr() < 1.0E-14) {
				return;
			}
			body.setPos(body.position().add(correction));
			if (motion != null) {
				motion.resolve(body, correction.normalize());
			}
		}
	}

	private static Vec3 deepestPenetration(PhysicsPropEntity body, OrientedBox box) {
		Vec3 correction = Vec3.ZERO;
		for (var shape : PhysicsWorld.blocks(body.level(), body, box.bounds())) {
			for (var obstacle : shape.toAabbs()) {
				Vec3 delta = box.minimumTranslationVector(OrientedBox.fromAabb(obstacle));
				if (delta != null && delta.lengthSqr() > correction.lengthSqr()) {
					correction = delta;
				}
			}
		}
		return correction;
	}

	private static double adjust(double current, double change) {
		return Mth.clamp(current + Mth.clamp(change, -PhysicsPropEntity.MAX_CONTACT_TORQUE_DEG,
						PhysicsPropEntity.MAX_CONTACT_TORQUE_DEG), -PhysicsPropEntity.MAX_ANGULAR_SPEED_DEG,
				PhysicsPropEntity.MAX_ANGULAR_SPEED_DEG);
	}

	void integrate(PhysicsPropEntity body, OrientedBox initial) {
		Vec3 half = initial.halfExtents();
		double angularTravel = Math.toRadians(spin.length()) * half.length();
		double thickness = initial.isHollow() ? 0.03125 : Math.min(half.x, Math.min(half.y, half.z));
		int steps = Mth.clamp((int) Math.ceil(Math.max(velocity.length(), angularTravel / Math.max(0.02, thickness * 0.75))), 1, MAX_STEPS);
		double fraction = 1.0 / steps;
		boolean sticky = body.sticksOnContact();
		if (!sticky) {
			separate(body, initial, this);
		}
		for (int step = 0; step < steps; step++) {
			if (sticky && StickyContact.attach(body, velocity.scale(fraction))) {
				return;
			}
			translate(body, fraction);
			if (body.isRemoved()) {
				return;
			}
			if (spin.lengthSqr() > 1.0E-10) {
				body.advanceRotation((float) (spin.x * fraction), (float) (spin.y * fraction), (float) (spin.z * fraction));
				if (sticky && StickyContact.attach(body, Vec3.ZERO)) {
					return;
				}
				separate(body, this);
			}
			if (supported && velocity.lengthSqr() < 1.0E-10 && spin.lengthSqr() < 1.0E-8) {
				break;
			}
		}
	}

	private void translate(PhysicsPropEntity body, double remaining) {
		for (int pass = 0; pass < CONTACT_PASSES && remaining > 1.0E-8; pass++) {
			Vec3 desired = velocity.scale(remaining);
			if (desired.lengthSqr() < 1.0E-16) {
				return;
			}
			Vec3 travel = EntityMovementContacts.clipHollowPropMotion(body, desired);
			if (!travel.equals(desired)) {
				velocity = travel.scale(1.0 / remaining);
			}
			OrientedBox.Impact impact = sweep(body, EntityContactBoxes.at(body), travel);
			if (impact == null) {
				body.setPos(body.position().add(travel));
				return;
			}
			body.setPos(body.position().add(travel.scale(impact.time())).add(impact.normal().scale(SKIN)));
			if (impact.normal().y > 0.99 && body.onGroundContact()) {
				return;
			}
			remaining *= 1.0 - impact.time();
			resolve(body, impact.normal());
		}
	}

	private void resolve(PhysicsPropEntity body, Vec3 normal) {
		double closing = -velocity.dot(normal);
		if (closing <= 1.0E-9) {
			return;
		}
		double impulse = normal.y > 0.5 ? Math.min(closing, body.getPhysicsGravity()) : 0;
		impulse += (closing - impulse) * PhysicsPropEntity.IMPACT_IMPULSE_FACTOR;
		Vec3 moment = body.computeContactTorqueDeg(EntityContactBoxes.at(body), normal, impulse);
		torque(moment.x, moment.y, moment.z);
		if (normal.y > 0.99999) {
			land(closing, restitution);
		} else {
			if (normal.y < -0.99999) {
				ceiling();
			} else {
				wall(normal);
				if (normal.y > 0.5 && closing <= PhysicsPropEntity.SETTLE_SPEED_Y) {
					supported = true;
				}
			}
		}
	}

	void torque(double pitch, double yaw, double roll) {
		spin = new Vec3(adjust(spin.x, pitch), adjust(spin.y, yaw), adjust(spin.z, roll));
	}

	void wall(Vec3 normal) {
		double approach = -velocity.dot(normal);
		if (approach <= 0.0) {
			return;
		}
		Vec3 tangent = velocity.add(normal.scale(approach));
		if (approach <= MIN_BOUNCE) {
			velocity = tangent;
			return;
		}
		velocity = tangent.scale(tangentDamping).add(normal.scale(approach * restitution));
		spin = spin.scale(SPIN_DAMPING);
		hitWall = true;
	}

	void ceiling() {
		if (velocity.y <= 0.0) {
			return;
		}
		boolean bounce = velocity.y > MIN_BOUNCE;
		velocity = new Vec3(velocity.x, bounce ? -velocity.y * restitution : 0.0, velocity.z);
		if (bounce) {
			spin = spin.scale(SPIN_DAMPING);
		}
		hitWall |= bounce;
		hitCeiling = true;
	}

	void land(double closingSpeed, double elasticity) {
		double rebound = closingSpeed > PhysicsPropEntity.SETTLE_SPEED_Y ? closingSpeed * elasticity : 0.0;
		supported = rebound <= MIN_BOUNCE;
		hitGround |= closingSpeed > PhysicsPropEntity.GROUND_IMPACT_SPEED_Y;
		double drag = frictionApplied ? 1.0 : friction;
		velocity = new Vec3(velocity.x * drag, supported ? 0.0 : rebound, velocity.z * drag);
		frictionApplied = true;
		if (!supported) {
			spin = spin.scale(0.55);
		}
	}

	void settle() {
		boolean resting = velocity.horizontalDistanceSqr() < PhysicsPropEntity.SETTLE_SPEED_HORIZ_SQR;
		if (resting) {
			velocity = new Vec3(0.0, velocity.y, 0.0);
		}
		spin = spin.scale(resting ? 0.50 : 0.65);
	}
}
