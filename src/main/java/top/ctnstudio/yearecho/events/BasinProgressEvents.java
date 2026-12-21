package top.ctnstudio.yearecho.events;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.mixin.entity.ServerPlayerTeleportSequenceAccessor;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.entity.BasinHeadLandingUtil;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class BasinProgressEvents {
	private static final Map<BlastField, UUID> IGNITERS = new WeakHashMap<>();
	private static final Map<ServerLevel, Vec3> TNT = new WeakHashMap<>();
	private static final Map<ServerPlayer, Ride> RIDES = new WeakHashMap<>();
	private static final Map<ServerPlayer, Balance> BALANCES = new WeakHashMap<>();

	// 模组爆炸复用同一个爆炸场，原版爆炸在每次查询时都会新建爆炸场。
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void beforeBlast(ExplosionEvent.Detonate event) {
		if (!(event.getLevel() instanceof ServerLevel level) || !BasinHeadLandingEvents.hasProps(level)) {
			return;
		}
		var explosion = event.getExplosion();
		Vec3 origin = explosion.center();
		if (explosion.getDirectSourceEntity() instanceof PrimedTnt) {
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

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void afterBlast(ExplosionEvent.Detonate event) {
		if (event.getLevel() instanceof ServerLevel level && event.getExplosion().getDirectSourceEntity() instanceof PrimedTnt) {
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

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void fallDamage(LivingDamageEvent.Post event) {
		if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0
				&& event.getSource().is(DamageTypeTags.IS_FALL)) {
			RIDES.remove(player);
		}
	}

	@SubscribeEvent
	public static void left(EntityLeaveLevelEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			RIDES.remove(player);
			BALANCES.remove(player);
		}
	}

	private static void landing(ServerPlayer player, Ride ride) {
		if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.getAbilities().flying
				|| player.isInLava() || teleportSequence(player) != ride.teleport || player.tickCount - ride.startTick > 600) {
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

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void killed(LivingDeathEvent event) {
		if (event.getEntity() instanceof Enemy && event.getSource().getEntity() instanceof ServerPlayer killer
				&& killer.getItemBySlot(EquipmentSlot.HEAD).is(YearEchoItems.IRON_BASIN.get())) {
			FestivalProgress.trigger(killer, "basin_helmet_combat");
		}
	}

	private static boolean floating(FlyingBasinEntity basin) {
		if (!basin.isAlive() || basin.isBucket() || basin.onGround() || basin.isAirborne() || basin.isGlued()
				|| basin.isPassenger() || basin.isFireworkCarried()) {
			return false;
		}
		double bottom = basin.getBoundingBox().minY;
		BlockPos pos = BlockPos.containing(basin.getX(), bottom - 0.06, basin.getZ());
		var level = basin.level();
		if (!level.hasChunkAt(pos)) {
			return false;
		}
		var fluid = level.getFluidState(pos);
		return fluid.is(FluidTags.LAVA) && !level.getFluidState(pos.above()).is(FluidTags.LAVA)
				&& Math.abs(pos.getY() + fluid.getHeight(level, pos) - bottom) <= 0.12;
	}

	@SubscribeEvent
	public static void tick(PlayerTickEvent.Post event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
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
		if (!player.isAlive() || !player.onGround() || player.isSpectator() || player.isInLava()
				|| !BasinHeadLandingEvents.hasProps(player.level())) {
			return null;
		}
		var feet = player.getBoundingBox().inflate(0, 0.12, 0);
		for (var basin : player.level().getEntitiesOfClass(FlyingBasinEntity.class, feet, BasinProgressEvents::floating)) {
			if (standing(player, basin)) {
				return basin.getUUID();
			}
		}
		return null;
	}

	public static final class Flight {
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
			} else if (!bucket && target instanceof Enemy && target.isDeadOrDying()) {
				awardOwner(level, "basin_impact_kill");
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

	private static final class Ride {
		final int startTick;
		final int teleport;
		final double startY;
		boolean rose;

		Ride(ServerPlayer player) {
			startTick = player.tickCount;
			teleport = teleportSequence(player);
			startY = player.getY();
		}
	}

	private static final class Balance {
		final UUID basin;
		int ticks;

		Balance(UUID basin) {
			this.basin = basin;
		}
	}
}
