package top.ctnstudio.yearecho.server.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.mixin.entity.ServerPlayerTeleportSequenceAccessor;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.entity.BasinHeadLandingUtil;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public class BasinProgress {
	private static final Map<BlastField, UUID> IGNITERS = new WeakHashMap<>();
	private static final Map<ServerLevel, Vec3> TNT = new WeakHashMap<>();
	private static final Map<ServerPlayer, Ride> RIDES = new WeakHashMap<>();
	private static final Map<ServerPlayer, Balance> BALANCES = new WeakHashMap<>();

	// 模组爆炸复用同一个爆炸场，原版爆炸在每次查询时都会新建爆炸场。
	public static void beforeBlast(ServerLevel level, Explosion explosion) {
		if (!BasinContacts.hasProps(level)) {
			return;
		}

		Vec3 origin = PhysicsWorld.center(explosion);
		if (PhysicsWorld.direct(explosion) instanceof PrimedTnt) {
			TNT.put(level, origin);
			return;
		}
		BlastField field = FirecrackerExplosion.fieldFor(explosion, level, origin, 1);
		if (field != FirecrackerExplosion.fieldFor(explosion, level, origin, 1)) {
			return;
		}
		// TNT 对应的引线记录由正常引爆流程消费，此处只读取。
		PyroProgress.chain(level, explosion, null, owner -> IGNITERS.put(field, owner));
	}

	public static void afterBlast(ServerLevel level, Explosion explosion) {
		if (PhysicsWorld.direct(explosion) instanceof PrimedTnt) {
			TNT.remove(level);
		}
	}

	public static Flight launched(FlyingBasinEntity basin, BlastField field, @Nullable UUID launcher) {
		var box = EntityContactBoxes.at(basin);
		Vec3 offset = field.origin().subtract(box.center());
		boolean underneath = !basin.isBucket() && box.axisY().y < -0.5 && offset.y <= 0.0
				&& Math.abs(offset.dot(box.axisX())) <= box.halfExtents().x
				&& Math.abs(offset.dot(box.axisZ())) <= box.halfExtents().z;
		boolean device = IGNITERS.containsKey(field) || field.origin().equals(TNT.get(basin.level()));
		UUID igniter = IGNITERS.get(field);
		return new Flight(igniter != null ? igniter : launcher, basin.getY(), underneath, device);
	}

	private static boolean standing(ServerPlayer player, FlyingBasinEntity basin) {
		if (!player.onGround() || player.isPassenger() || player.getAbilities().flying || player.isSpectator()) {
			return false;
		}
		var top = BasinHeadLandingUtil.riderZone(EntityContactBoxes.at(basin), 0, 0.12);
		return BasinHeadLandingUtil.standsAbove(top, EntityContactBoxes.at(player));
	}

	private static int teleportSequence(ServerPlayer player) {
		return ((ServerPlayerTeleportSequenceAccessor) player.connection).yearEcho$getTeleportSequence();
	}

	public static void fallDamage(ServerPlayer player) {
		RIDES.remove(player);
	}

	static void left(ServerPlayer player) {
		RIDES.remove(player);
		BALANCES.remove(player);
	}

	private static boolean eligible(ServerPlayer player) {
		return player.isAlive() && !player.isSpectator() && !player.isInLava();
	}

	private static void landing(ServerPlayer player, Ride ride) {
		if (!eligible(player) || player.isPassenger() || player.getAbilities().flying || !ride.continues(player)) {
			RIDES.remove(player);
			return;
		}
		if (!player.onGround() && !player.isInWater()) {
			if (player.getY() > ride.startY + 0.1) {
				ride.rose = true;
			}
			return;
		}
		if (ride.rose) {
			FestivalProgress.trigger(player, "basin_rider_launch");
		}
		if (ride.rose || player.tickCount - ride.startTick > 2) {
			RIDES.remove(player);
		}
	}

	private static boolean floating(FlyingBasinEntity basin) {
		if (!basin.isAlive() || basin.isBucket() || basin.onGround() || basin.isAirborne()) {
			return false;
		}

		if (basin.isGlued() || basin.isPassenger() || basin.isFireworkCarried()) {
			return false;
		}

		double bottom = basin.getBoundingBox().minY;
		BlockPos pos = BlockPos.containing(basin.getX(), bottom - 0.06, basin.getZ());
		var level = basin.level();
		if (!PhysicsWorld.loaded(level, pos)) {
			return false;
		}
		var fluid = level.getFluidState(pos);
		return fluid.is(FluidTags.LAVA) && !level.getFluidState(pos.above()).is(FluidTags.LAVA)
				&& Math.abs(pos.getY() + fluid.getHeight(level, pos) - bottom) <= 0.12;
	}

	public static void tick(ServerPlayer player) {
		Ride ride = RIDES.get(player);
		if (ride != null) {
			landing(player, ride);
		}
		UUID basin = floatingSupport(player);
		if (basin == null) {
			BALANCES.remove(player);
			return;
		}
		Balance balance = BALANCES.get(player);
		if (balance == null || !balance.basin.equals(basin)) {
			balance = new Balance(basin);
			BALANCES.put(player, balance);
		}
		if (++balance.ticks == 10) {
			FestivalProgress.trigger(player, "lava_basin_float");
		}
	}

	private static @Nullable UUID floatingSupport(ServerPlayer player) {
		if (!eligible(player) || !player.onGround() || !BasinContacts.hasProps(player.level())) {
			return null;
		}
		var feet = player.getBoundingBox().inflate(0, 0.12, 0);
		for (var basin : player.level().getEntitiesOfClass(FlyingBasinEntity.class, feet, BasinProgress::floating)) {
			if (standing(player, basin)) {
				return basin.getUUID();
			}
		}
		return null;
	}

	public static class Flight {
		private final @Nullable UUID owner;
		private final double startY;
		private final boolean underneath;
		private boolean skyPending;

		private Flight(@Nullable UUID owner, double startY, boolean underneath, boolean device) {
			this.owner = owner;
			this.startY = startY;
			this.underneath = underneath;
			this.skyPending = owner != null && underneath && device;
		}

		public void checkHeight(ServerLevel level, double y) {
			if (skyPending && y - startY >= 15) {
				skyPending = false;
				awardOwner(level, "basin_sky_high");
			}
		}

		public void rider(FlyingBasinEntity basin, ServerPlayer player) {
			RIDES.remove(player);
			if (underneath && basin.getDeltaMovement().y > 0 && standing(player, basin)) {
				RIDES.put(player, new Ride(player));
			}
		}

		public void damaged(ServerLevel level, LivingEntity target, boolean bucket) {
			if (target instanceof ServerPlayer victim) {
				FestivalProgress.trigger(victim, "basin_self_hazard_warning");
			} else {
				if (!bucket && target instanceof Enemy && target.isDeadOrDying()) {
					awardOwner(level, "basin_impact_kill");
				}
			}
		}

		private void awardOwner(ServerLevel level, String id) {
			if (owner == null) {
				return;
			}
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
			if (player != null) {
				FestivalProgress.trigger(player, id);
			}
		}
	}

	private static class Ride {
		final int startTick;
		final int teleport;
		final double startY;
		boolean rose;

		Ride(ServerPlayer player) {
			startTick = player.tickCount;
			teleport = teleportSequence(player);
			startY = player.getY();
		}

		boolean continues(ServerPlayer player) {
			return teleportSequence(player) == teleport && player.tickCount - startTick <= 600;
		}
	}

	private static class Balance {
		final UUID basin;
		int ticks;

		Balance(UUID basin) {
			this.basin = basin;
		}
	}
}
