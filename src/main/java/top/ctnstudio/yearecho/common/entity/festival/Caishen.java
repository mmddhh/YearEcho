package top.ctnstudio.yearecho.common.entity.festival;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public class Caishen extends PathfinderMob implements GeoEntity {
	private static final EntityDataAccessor<Byte> CAST = SynchedEntityData.defineId(Caishen.class, EntityDataSerializers.BYTE);
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
	private static final RawAnimation DEFEAT = RawAnimation.begin().thenPlayAndHold("defeat");
	private static final RawAnimation[] CASTS = {
			RawAnimation.begin().thenPlayAndHold("coin"), RawAnimation.begin().thenPlayAndHold("ingot"),
			RawAnimation.begin().thenPlayAndHold("envelope")
	};
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
	private int cooldown = 40;
	private int nextSkill;
	private Vec3 mark = Vec3.ZERO;

	public Caishen(EntityType<? extends Caishen> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder attributes() {
		return createMobAttributes().add(Attributes.MAX_HEALTH, 160).add(Attributes.MOVEMENT_SPEED, .27)
				.add(Attributes.FOLLOW_RANGE, 32).add(Attributes.KNOCKBACK_RESISTANCE, .65);
	}

	public static boolean summon(ServerLevel level, BlockPos pos, ServerPlayer player) {
		if (level.getDifficulty() == Difficulty.PEACEFUL
				|| !level.getEntitiesOfClass(Caishen.class, new AABB(pos).inflate(32)).isEmpty()) {
			return false;
		}
		Caishen boss = new Caishen(YearEchoEntityTypes.CAISHEN.get(), level);
		boss.setPos(Vec3.atBottomCenterOf(pos.above()));
		if (!level.noCollision(boss) || !level.getWorldBorder().isWithinBounds(boss.getBoundingBox())) {
			return false;
		}
		if (!player.isCreative()) {
			boss.setTarget(player);
		}
		return level.addFreshEntity(boss);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(CAST, (byte) 0);
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		bar.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		bar.removePlayer(player);
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		bar.setProgress(getHealth() / getMaxHealth());
		if (!(getTarget() instanceof Player target) || !canAttack(target) || level().getDifficulty() == Difficulty.PEACEFUL) {
			getNavigation().stop();
			entityData.set(CAST, (byte) 0);
			cooldown = 40;
			return;
		}
		getLookControl().setLookAt(target, 30, 30);
		if (distanceToSqr(target) > 18 * 18 || !hasLineOfSight(target)) {
			if (tickCount % 10 == 0) {
				getNavigation().moveTo(target, 1);
			}
			entityData.set(CAST, (byte) 0);
			cooldown = Math.max(cooldown, 30);
			return;
		}
		getNavigation().stop();
		if (--cooldown == 20) {
			mark = target.position();
			entityData.set(CAST, (byte) (nextSkill + 1));
			playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1, .7F + nextSkill * .3F);
		}
		if (cooldown > 0 && cooldown <= 20 && cooldown % 4 == 0 && level() instanceof ServerLevel server) {
			server.sendParticles(ParticleTypes.CRIT, mark.x, mark.y + .2, mark.z, 12, .65, .1, .65, 0);
		}
		if (cooldown == 0) {
			cast();
			nextSkill = (nextSkill + 1) % CASTS.length;
			cooldown = 60;
		} else {
			if (cooldown == 50) {
				entityData.set(CAST, (byte) 0);
			}
		}
	}

	private void cast() {
		Vec3 origin = getEyePosition();
		Vec3 center = mark.add(0, .9, 0);
		Vec3 aim = center.subtract(origin).normalize();
		switch (nextSkill) {
			case 0 -> {
				for (int i = -2; i <= 2; i++) {
					CaishenProjectile.launch(this, YearEchoItems.COPPER_COIN.get(), origin, aim.yRot(i * .14F).scale(.95));
				}
			}
			case 1 -> {
				int height = 2;
				while (height < 7 && level().isEmptyBlock(BlockPos.containing(mark.add(0, height, 0)))) {
					height++;
				}
				CaishenProjectile.launch(this, YearEchoItems.GOLD_INGOT_SYCEE.get(), mark.add(0, height - .45, 0), new Vec3(0, -.8, 0));
			}
			case 2 -> {
				Vec3 side = new Vec3(-aim.z, 0, aim.x).normalize();
				if (side.lengthSqr() < .01) {
					side = new Vec3(1, 0, 0);
				}
				for (int sign : new int[]{-1, 1}) {
					Vec3 offset = side.scale(sign);
					CaishenProjectile.launch(this, YearEchoItems.RED_ENVELOPE.get(), center.add(offset.scale(4)), offset.scale(-.45));
				}
			}
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<Caishen>(this, "festival", 2, state -> {
			if (isDeadOrDying()) {
				return state.setAndContinue(DEFEAT);
			}
			int cast = entityData.get(CAST);
			if (cast > 0) {
				return state.setAndContinue(CASTS[cast - 1]);
			}
			return state.setAndContinue(state.isMoving() ? WALK : IDLE);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}
}
