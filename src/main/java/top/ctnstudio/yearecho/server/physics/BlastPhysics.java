package top.ctnstudio.yearecho.server.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.entity.BasinHeadLandingUtil;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsItemEntity;

import java.util.List;

public class BlastPhysics {
	/** 按爆炸现场调整受影响实体并结算冲量，返回用于连锁进度归属的发射者。 */
	public static @Nullable ServerPlayer apply(ServerLevel server, Explosion explosion, List<Entity> affected) {
		if (PhysicsWorld.direct(explosion) instanceof PrimedTnt tnt) {
			FlyingBasinEntity.updateTntBasins(server, tnt);
		}
		Vec3 center = PhysicsWorld.center(explosion);
		float power = Math.max(FirecrackerExplosion.SNAP_POWER, PhysicsWorld.radius(explosion));
		BlastField field = FirecrackerExplosion.fieldFor(explosion, server, center, power);
		double range = field.range();
		double rangeSqr = range * range;
		ServerPlayer launcher = PhysicsWorld.indirect(explosion) instanceof ServerPlayer player ? player : null;

		AABB area = new AABB(center, center).inflate(range);
		List<Entity> bodies = PhysicsWorld.entities(server, (Entity) null, area,
				entity -> entity instanceof IPhysicsBody && !(entity instanceof BigRedFirecracker)
						&& entity.isAlive() && entity.position().distanceToSqr(center) <= rangeSqr);
		bodies.addAll(BigRedFirecracker.near(server, area));
		protectRiders(affected, bodies, center, rangeSqr);
		applyImpulses(explosion, bodies, field, launcher);
		return launcher;
	}

	private static void protectRiders(List<Entity> affected, List<Entity> bodies, Vec3 center, double rangeSqr) {
		affected.removeIf(entity -> entity instanceof BigRedFirecracker
				|| entity instanceof PhysicsItemEntity && entity.position().distanceToSqr(center) <= rangeSqr);
		for (Entity body : bodies) {
			if (!(body instanceof FlyingBasinEntity basin)) {
				continue;
			}
			OrientedBox basinBox = EntityContactBoxes.at(basin);
			if (center.subtract(BasinHeadLandingUtil.topCenter(basinBox)).dot(BasinHeadLandingUtil.upAxis(basinBox)) <= 0.1) {
				OrientedBox riderZone = BasinHeadLandingUtil.riderZone(basinBox, 0.25, 0.8);
				affected.removeIf(entity -> entity != basin
						&& BasinHeadLandingUtil.standsAbove(riderZone, EntityContactBoxes.at(entity)));
			}
		}
	}

	private static void applyImpulses(Explosion explosion, List<Entity> bodies, BlastField field, @Nullable ServerPlayer launcher) {
		if (PhysicsWorld.direct(explosion) instanceof FireworkCarrierEntity carrier) {
			FlyingBasinEntity carried = carrier.carriedBasin();
			if (carried != null) {
				carried.releaseFromFireworkBlast(field, launcher);
			}
		}
		for (Entity body : bodies) {
			if (body instanceof FlyingBasinEntity basin) {
				basin.launchFromBlast(field, launcher);
				continue;
			}
			if (body == PhysicsWorld.direct(explosion) || !(body instanceof IPhysicsBody prop)) {
				continue;
			}
			boolean pushed = prop.applyBlastImpulse(field, 1.0F, 1.2F);
			if (pushed && body instanceof FireworkCarrierEntity firework && PhysicsWorld.direct(explosion) instanceof PrimedTnt tnt) {
				firework.markTntImpulse(tnt);
			}
		}
	}
}
