package top.ctnstudio.yearecho.common.entity.festival;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class NianBeast extends PathfinderMob implements GeoEntity {
	private static final int FLIGHT_COOLDOWN = 600;
	private static final int WINDUP = 100;
	private static final int STUN = 300;
	private static final int RETREAT = 60;
	private static final int RAID = 120;
	private static final EntityDataAccessor<Integer> POSE = SynchedEntityData.defineId(NianBeast.class, EntityDataSerializers.INT);
	private static final AttributeModifier PIERCE = new AttributeModifier(YearEcho.id("nian_claw"), -0.3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	private static final AttributeModifier SOFTEN = new AttributeModifier(YearEcho.id("nian_toughness"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final ServerBossEvent interestBar = new ServerBossEvent(Component.translatable("boss.yearecho.nian.interest"),
			BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
	private final ServerBossEvent hungerBar = new ServerBossEvent(Component.translatable("boss.yearecho.nian.satiety"),
			BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
	private final NianField field = new NianField();
	private final Set<UUID> participants = new HashSet<>();
	private final Set<UUID> burning = new HashSet<>();
	private float interest = 100;
	private float satiety = 100;
	private int stunTicks;
	private int retreatTicks;
	private int stealCooldown;
	private int flightCooldown = FLIGHT_COOLDOWN;
	private int windup;
	private int flying;
	private int raid;
	private int kitchen;
	private int groundSkill;
	private int nextAttack = 30;
	private int followUp;
	private int poseTicks;
	private int dive;
	private int carry;
	private int throwTicks;
	private int snowballDelay;
	private boolean grab;
	private boolean sitting;
	private @Nullable UUID owner;
	private @Nullable UUID opponent;
	private @Nullable UUID thrown;

	public NianBeast(EntityType<? extends NianBeast> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder attributes() {
		return createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.31).add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
	}

	private static boolean festivalFood(ItemStack food) {
		return food.is(YearEchoItems.DUMPLING.get()) || food.is(YearEchoItems.TANGYUAN.get())
				|| food.is(YearEchoItems.YUANXIAO.get()) || food.is(YearEchoItems.CANDY.get())
				|| food.is(YearEchoItems.RED_DATE.get()) || food.is(YearEchoItems.RICE_CAKE.get())
				|| food.is(YearEchoItems.POON_CHOI.get()) || food.is(YearEchoItems.WHOLE_FISH.get())
				|| food.is(YearEchoItems.KITCHEN_GOD_CANDY.get()) || food.is(YearEchoItems.GRANDMAS_PICKLED_GREENS.get())
				|| food.is(YearEchoItems.BEIJING_SAUCE_PORK.get()) || food.is(YearEchoItems.PINE_NUT_CORN.get())
				|| food.is(YearEchoItems.GINGER_COLA.get()) || food.is(YearEchoItems.BRAISED_LIONS_HEAD.get())
				|| food.is(YearEchoItems.CANDIED_SWEET_POTATO.get()) || food.is(YearEchoItems.LANGFANG_PORK_GARLIC_SCAPES.get())
				|| food.is(YearEchoItems.BAODING_BRAISED_CHICKEN.get()) || food.is(YearEchoItems.CRISPY_PORK.get())
				|| food.is(YearEchoItems.JIANFU_PORK.get()) || food.is(YearEchoItems.ROAST_CHICKEN.get());
	}

	private static void lockHotbar(ServerPlayer player) {
		// 原版按物品类型共享冷却时间，副手也受影响。
		var cooldowns = player.getCooldowns();
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.isEmpty() || player.getOffhandItem().is(stack.getItem()) || cooldowns.isOnCooldown(stack.getItem())) {
				continue;
			}
			cooldowns.addCooldown(stack.getItem(), 5);
		}
	}

	private static @Nullable UUID uuid(String value) {
		if (value.isEmpty()) {
			return null;
		}
		try {
			return UUID.fromString(value);
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(POSE, 0);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<NianBeast>(this, "nian", 2, state -> {
			Pose pose = Pose.values()[getEntityData().get(POSE)];
			if (pose == Pose.IDLE && state.isMoving()) {
				pose = Pose.WALK;
			}
			return state.setAndContinue(pose.animation);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	private void pose(Pose pose, int ticks) {
		getEntityData().set(POSE, pose.ordinal());
		poseTicks = ticks;
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		interestBar.addPlayer(player);
		hungerBar.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		interestBar.removePlayer(player);
		hungerBar.removePlayer(player);
	}

	public boolean wild() {
		return owner == null;
	}

	public boolean takingOff() {
		return windup > 0;
	}

	public boolean bombing() {
		return raid > 0;
	}

	public boolean cooking() {
		return kitchen > 0;
	}

	public boolean snowingAt(BlockPos pos) {
		return field.snowingAt(pos);
	}

	@Override
	public boolean hurt(DamageSource source, float damage) {
		if (!(level() instanceof ServerLevel server)) {
			return false;
		}
		if (source.is(DamageTypes.GENERIC_KILL)) {
			field.finish(server);
			return super.hurt(source, damage);
		}
		if (!wild() || retreatTicks > 0 || stunTicks > 0 || source.is(DamageTypes.FALL)) {
			return false;
		}
		Entity direct = source.getDirectEntity();
		boolean cracker = source.is(DamageTypeTags.IS_EXPLOSION) && (direct == null || direct instanceof Player
				|| YearEcho.MOD_ID.equals(EntityType.getKey(direct.getType()).getNamespace()));
		boolean snowball = direct instanceof Snowball;
		if (flying > 0 && direct instanceof LivingEntity && !cracker) {
			return false;
		}
		if (!cracker && !snowball && (damage <= 0 || source.getEntity() == null)) {
			return false;
		}
		if (source.getEntity() instanceof LivingEntity attacker && attacker != this) {
			provoke(attacker);
			if ((cracker || snowball) && snowballDelay <= 0) {
				shoot(server, attacker, false);
				snowballDelay = 16;
			}
		}
		float loss = cracker ? (6 + damage) * (flying > 0 ? 1.15F : 1) : Math.min(4, 1 + damage * 0.2F);
		interest = Math.max(0, interest - loss);
		satiety = Math.max(0, satiety - 1);
		if (interest == 0 || satiety == 0) {
			stopFight();
		} else {
			if (!takingOff() && poseTicks <= 0) {
				pose(Pose.STARTLE, 7);
			}
		}
		return true;
	}

	private void provoke(LivingEntity attacker) {
		if (attacker instanceof ServerPlayer player) {
			participants.add(player.getUUID());
		}
		if (carry == 0 && !attacker.isSpectator() && !(attacker instanceof Player player && player.isCreative())) {
			opponent = attacker.getUUID();
		}
	}

	public void interruptLaunch(ServerPlayer player) {
		if (!takingOff()) {
			return;
		}
		windup = 0;
		flightCooldown = FLIGHT_COOLDOWN / 2;
		setNoGravity(false);
		setDeltaMovement(0, -0.65, 0);
		pose(Pose.STARTLE, 16);
		participants.add(player.getUUID());
	}

	public boolean steal(ServerPlayer player) {
		if (!wild() || stunTicks > 0 || retreatTicks > 0 || stealCooldown > 0 || cooking() || !hasLineOfSight(player)) {
			return false;
		}
		stealCooldown = 20 + (int) satiety;
		satiety = Math.min(100, satiety + 10);
		interest = Math.min(100, interest + 5);
		pose(Pose.BITE, 12);
		interruptLaunch(player);
		playSound(SoundEvents.PLAYER_BURP, 1, 0.8F);
		return true;
	}

	private void stopFight() {
		getNavigation().stop();
		windup = flying = raid = kitchen = followUp = dive = carry = 0;
		ejectPassengers();
		setNoGravity(false);
		burning.clear();
		if (interest <= 0) {
			retreatTicks = RETREAT;
			pose(Pose.DEFEAT, RETREAT);
		} else {
			stunTicks = STUN;
			pose(Pose.STUNNED, STUN);
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack food = player.getItemInHand(hand);
		if (player.getUUID().equals(owner) && food.isEmpty()) {
			if (!level().isClientSide()) {
				sitting = !sitting;
				getNavigation().stop();
			}
			return InteractionResult.SUCCESS;
		}
		if (getEntityData().get(POSE) != Pose.STUNNED.ordinal() || !festivalFood(food)) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer feeder && stunTicks > 0) {
			if (!feeder.isCreative()) {
				food.shrink(1);
			}
			participants.add(feeder.getUUID());
			boolean tamed = random.nextInt(10) == 0;
			feeder.serverLevel().sendParticles(tamed ? ParticleTypes.HEART : ParticleTypes.SMOKE,
					getX(), getY(1), getZ(), 8, 0.6, 0.3, 0.6, 0.03);
			if (tamed) {
				owner = player.getUUID();
				stunTicks = 0;
				opponent = null;
				interest = satiety = 100;
				pose(Pose.IDLE, 0);
				interestBar.setVisible(false);
				hungerBar.setVisible(false);
				reward(feeder.serverLevel());
			}
		}
		return InteractionResult.SUCCESS;
	}

	private void leaveLoot(ServerLevel server) {
		Player player = opponent == null ? null : server.getPlayerByUUID(opponent);
		DamageSource source = player == null ? damageSources().generic() : damageSources().playerAttack(player);
		dropFromLootTable(source, player != null);
	}

	private void reward(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (participants.contains(player.getUUID()) && !player.isSpectator()) {
				FestivalProgress.trigger(player, "nian_boss_clear");
			}
		}
		participants.clear();
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel server) || !isAlive()) {
			return;
		}
		field.tick(server);
		if (owner != null) {
			Player master = level().getPlayerByUUID(owner);
			if (!sitting && master != null && tickCount % 10 == 0) {
				if (distanceToSqr(master) > 16) {
					getNavigation().moveTo(master, 1.15);
				} else {
					getNavigation().stop();
				}
			}
			return;
		}
		interestBar.setProgress(interest / 100);
		hungerBar.setProgress(satiety / 100);
		if (stunTicks > 0) {
			if (--stunTicks == 0) {
				pose(Pose.ROAR, 20);
				playSound(SoundEvents.RAVAGER_ROAR, 1, 1.2F);
				retreatTicks = RETREAT;
			}
			return;
		}
		if (retreatTicks > 0) {
			if (interest > 0 && retreatTicks <= 40) {
				setNoGravity(true);
				setDeltaMovement(0.22, 0.25, 0);
				pose(Pose.FLY, 2);
			}
			if (--retreatTicks == 0) {
				reward(server);
				if (interest == 0) {
					leaveLoot(server);
				}
				field.finish(server);
				discard();
			}
			return;
		}
		if (tickCount % 40 == 0 && --satiety <= 0) {
			satiety = 0;
			stopFight();
			return;
		}
		if (poseTicks > 0 && --poseTicks == 0) {
			pose(flying > 0 ? Pose.FLY : Pose.IDLE, 0);
		}
		if (stealCooldown > 0) {
			stealCooldown--;
		}
		if (snowballDelay > 0) {
			snowballDelay--;
		}
		if (throwTicks > 0) {
			throwTicks--;
		}
		if (kitchen > 0) {
			field.cook(server, blockPosition(), kitchen--);
		}
		if (tickCount % 20 == 0 && !burning.isEmpty()) {
			burning.removeIf(id -> !(server.getEntity(id) instanceof LivingEntity entity) || !entity.isAlive() || !entity.isOnFire());
			gain(burning.size());
		}
		LivingEntity target = opponent != null && server.getEntity(opponent) instanceof LivingEntity living ? living : null;
		if (target == null || !target.isAlive() || target.isSpectator() || distanceToSqr(target) > 48 * 48
				|| target instanceof Player player && player.isCreative()) {
			opponent = null;
			if (flying > 0 || takingOff()) {
				land();
			}
			if (tickCount % 40 == 0) {
				Player observer = level().getNearestPlayer(this, 16);
				if (observer != null) {
					circle(observer);
				}
			}
			return;
		}
		lookAt(target, 30, 30);
		if (flying > 0) {
			airAttack(server, target);
		} else {
			if (takingOff()) {
				rise();
			} else {
				groundAttack(server, target);
			}
		}
	}

	private void circle(LivingEntity target) {
		double angle = random.nextDouble() * Math.PI * 2;
		getNavigation().moveTo(target.getX() + Math.cos(angle) * 5, target.getY(), target.getZ() + Math.sin(angle) * 5, 0.85);
	}

	private void gain(float amount) {
		interest = Math.min(100, interest + amount);
	}

	private void groundAttack(ServerLevel server, LivingEntity target) {
		if (followUp > 0) {
			if (--followUp == 0) {
				if (groundSkill == 2) {
					sweep(server);
				} else {
					claw(target, groundSkill == 3);
				}
			}
			return;
		}
		if (--flightCooldown <= 0 && kitchen == 0) {
			getNavigation().stop();
			windup = WINDUP;
			setNoGravity(true);
			pose(Pose.ROAR, WINDUP);
			playSound(SoundEvents.RAVAGER_ROAR, 1, 0.9F);
			return;
		}
		if (--nextAttack > 0) {
			if (cooking() && nextAttack % 6 == 0) {
				getNavigation().moveTo(target, 1.65);
			}
			if (nextAttack % 20 == 0 && !cooking()) {
				circle(target);
			}
			return;
		}
		if (distanceToSqr(target) > 13 || !hasLineOfSight(target)) {
			if (tickCount % 8 == 0) {
				getNavigation().moveTo(target, cooking() ? 1.65 : 1.15);
			}
			return;
		}
		if (cooking()) {
			claw(target, true);
			followUp = 12;
			nextAttack = 16;
			return;
		}
		groundSkill = (groundSkill + 1) % 5;
		nextAttack = 36 + random.nextInt(20);
		switch (groundSkill) {
			case 0 -> {
				claw(target, false);
				followUp = 12;
			}
			case 1 -> {
				pose(Pose.BITE, 12);
				if (hit(target, 5) > 0) {
					satiety = Math.min(100, satiety + 3);
				}
			}
			case 2 -> {
				sweep(server);
				followUp = 12;
			}
			case 3 -> {
				kitchen = 140;
				getNavigation().moveTo(target, 1.65);
				claw(target, true);
				followUp = 12;
			}
			case 4 -> {
				pose(Pose.ROAR, 20);
				field.snow(server, blockPosition());
			}
		}
	}

	private float hit(LivingEntity target, float damage) {
		float before = target.getHealth();
		target.hurt(damageSources().mobAttack(this), damage);
		return Math.max(0, before - target.getHealth());
	}

	private void claw(LivingEntity target, boolean enhanced) {
		pose(Pose.SWIPE, 10);
		if (distanceToSqr(target) > 16 || !hasLineOfSight(target)) {
			return;
		}
		if (!enhanced) {
			hit(target, 4);
			return;
		}
		var armor = target.getAttribute(Attributes.ARMOR);
		var toughness = target.getAttribute(Attributes.ARMOR_TOUGHNESS);
		if (armor != null) {
			armor.addTransientModifier(PIERCE);
		}
		if (toughness != null) {
			toughness.addTransientModifier(SOFTEN);
		}
		try {
			float dealt = hit(target, 6);
			if (dealt > 0) {
				gain(dealt);
				satiety = Math.min(100, satiety + 2);
			}
		} finally {
			if (armor != null) {
				armor.removeModifier(PIERCE);
			}
			if (toughness != null) {
				toughness.removeModifier(SOFTEN);
			}
		}
	}

	private boolean enemy(LivingEntity entity) {
		return entity.isAlive() && !entity.isSpectator() && !(entity instanceof Player player && player.isCreative())
				&& (entity.getUUID().equals(opponent) || participants.contains(entity.getUUID()));
	}

	private void sweep(ServerLevel server) {
		pose(Pose.TAIL, 10);
		for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4, 2, 4), this::enemy)) {
			boolean airborne = !victim.onGround();
			if (!hasLineOfSight(victim) || hit(victim, airborne && victim.getArmorValue() > 0 ? 6 : 4) <= 0) {
				continue;
			}
			Vec3 away = victim.position().subtract(position()).multiply(1, 0, 1).normalize().scale(airborne ? 1.6 : 0.2);
			victim.setDeltaMovement(away.x, airborne ? 0.5 : 0.85, away.z);
			victim.hurtMarked = true;
			gain(2);
		}
	}

	private void rise() {
		setDeltaMovement(0, 0.024, 0);
		if (--windup == 0) {
			flying = 320;
			pose(Pose.FLY, 0);
		}
	}

	private void land() {
		flightCooldown = FLIGHT_COOLDOWN;
		windup = flying = carry = dive = raid = 0;
		ejectPassengers();
		setNoGravity(false);
		pose(Pose.IDLE, 0);
	}

	private void airAttack(ServerLevel server, LivingEntity target) {
		if (--flying <= 0) {
			land();
			return;
		}
		if (flying == 275 || flying == 200) {
			grab = flying == 200;
			dive = 28;
			pose(Pose.POUNCE, dive);
		}
		if (dive > 0) {
			dive--;
			flyTo(target.position(), 1.15);
			if (distanceToSqr(target) < 9 && hasLineOfSight(target)) {
				dive = 0;
				if (grab) {
					pose(Pose.BITE, 12);
					if (!target.isPassenger() && target.startRiding(this, true)) {
						carry = 20;
					}
				} else {
					sweep(server);
					setDeltaMovement(0, 1.1, 0);
				}
			}
			return;
		}
		if (carry > 0) {
			setDeltaMovement(0, 0.46, 0);
			if (--carry == 0 && hasPassenger(target)) {
				target.stopRiding();
				target.setDeltaMovement(0, -0.7, 0);
				target.hurtMarked = true;
				thrown = target.getUUID();
				throwTicks = 80;
			}
			return;
		}
		if (flying == 135) {
			raid = RAID;
			playSound(SoundEvents.RAVAGER_ROAR, 1, 1.1F);
		}
		double angle = flying * 0.06;
		flyTo(target.position().add(7 * Math.cos(angle), 7, 5 * Math.sin(angle)), 0.65);
		if (raid > 0) {
			for (ServerPlayer player : server.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(18))) {
				if (player.isCreative() || player.isSpectator()) {
					continue;
				}
				if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
					player.stopUsingItem();
				}
				if (raid % 5 == 0) {
					lockHotbar(player);
				}
			}
			if (--raid % 12 == 0) {
				shoot(server, target, true);
			}
		}
	}

	private void flyTo(Vec3 goal, double speed) {
		Vec3 delta = goal.subtract(position());
		setDeltaMovement(delta.normalize().scale(Math.min(speed, delta.length())));
	}

	private void shoot(ServerLevel level, LivingEntity target, boolean explosive) {
		Snowball projectile = new Snowball(level, this);
		if (explosive) {
			projectile.setItem(new ItemStack(YearEchoItems.FIRECRACKER_NORMAL.get()));
		}
		Vec3 aim = target.getBoundingBox().getCenter().subtract(projectile.position());
		projectile.shoot(aim.x, aim.y + aim.lengthSqr() * 0.006, aim.z, 1.6F, 0.5F);
		level.addFreshEntity(projectile);
		playSound(SoundEvents.SNOWBALL_THROW, 1, 0.85F);
	}

	public void impact(ServerLevel server, Vec3 point) {
		server.sendParticles(ParticleTypes.EXPLOSION, point.x, point.y, point.z, 1, 0, 0, 0, 0);
		server.playSound(null, BlockPos.containing(point), YearEchoSounds.FIRECRACKER_POP.get(), getSoundSource(), 1, 1);
		if (!wild() || retreatTicks > 0 || stunTicks > 0) {
			return;
		}
		for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(2.5), this::enemy)) {
			hit(victim, 3);
			victim.igniteForSeconds(3);
			if (victim.isOnFire()) {
				burning.add(victim.getUUID());
				gain(1);
			}
		}
	}

	public void landed(LivingEntity victim) {
		if (throwTicks > 0 && victim.getUUID().equals(thrown) && wild() && stunTicks == 0 && retreatTicks == 0) {
			gain(12);
			throwTicks = 0;
		}
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putFloat("Interest", interest);
		tag.putFloat("Satiety", satiety);
		tag.putInt("Stun", stunTicks);
		tag.putInt("Retreat", retreatTicks);
		tag.putInt("FlightCooldown", flightCooldown);
		tag.putInt("Windup", windup);
		tag.putInt("Flying", flying);
		tag.putInt("Raid", raid);
		tag.putInt("Kitchen", kitchen);
		tag.putInt("StealCooldown", stealCooldown);
		tag.putInt("GroundSkill", groundSkill);
		tag.putInt("Carry", carry);
		tag.putBoolean("Sitting", sitting);
		if (owner != null) {
			tag.putString("NianOwner", owner.toString());
		}
		if (opponent != null) {
			tag.putString("Opponent", opponent.toString());
		}
		tag.putString("Participants", String.join(",", participants.stream().map(UUID::toString).toList()));
		field.save(tag);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (!tag.contains("Interest")) {
			return;
		}
		interest = tag.getFloat("Interest");
		satiety = tag.getFloat("Satiety");
		stunTicks = tag.getInt("Stun");
		retreatTicks = tag.getInt("Retreat");
		flightCooldown = tag.getInt("FlightCooldown");
		windup = tag.getInt("Windup");
		flying = tag.getInt("Flying");
		raid = tag.getInt("Raid");
		kitchen = tag.getInt("Kitchen");
		stealCooldown = tag.getInt("StealCooldown");
		groundSkill = tag.getInt("GroundSkill");
		carry = tag.getInt("Carry");
		sitting = tag.getBoolean("Sitting");
		owner = uuid(tag.getString("NianOwner"));
		opponent = uuid(tag.getString("Opponent"));
		participants.clear();
		for (String id : tag.getString("Participants").split(",")) {
			UUID participant = uuid(id);
			if (participant != null) {
				participants.add(participant);
			}
		}
		field.load(tag);
		interestBar.setVisible(wild());
		hungerBar.setVisible(wild());
		if (stunTicks > 0) {
			pose(Pose.STUNNED, stunTicks);
		} else {
			if (retreatTicks > 0) {
				pose(Pose.DEFEAT, retreatTicks);
			} else {
			if (windup > 0) {
					pose(Pose.ROAR, windup);
				} else {
				if (flying > 0) {
						pose(Pose.FLY, 0);
					}
			}
		}
		}
	}

	private enum Pose {
		IDLE("idle"), WALK("walk"), FLY("fly"), STUNNED("stun"), DEFEAT("defeat"), ROAR("roar"),
		STARTLE("startle"), POUNCE("pounce"), SWIPE("swipe"), BITE("bite"), TAIL("tail_sweep");

		final RawAnimation animation;

		Pose(String name) {
			animation = RawAnimation.begin().thenLoop(name);
		}
	}
}
