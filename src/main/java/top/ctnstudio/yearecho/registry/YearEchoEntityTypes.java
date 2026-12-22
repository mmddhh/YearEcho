package top.ctnstudio.yearecho.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.festival.Caishen;
import top.ctnstudio.yearecho.common.entity.festival.CaishenProjectile;
import top.ctnstudio.yearecho.common.entity.festival.FestivalChild;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.common.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.common.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.common.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

public final class YearEchoEntityTypes {
	public static final AABB BIG_FIRECRACKER_BOUNDS = body(6.0, 12.0, 6.0);
	public static final AABB FIREWORK_ROCKET_BOUNDS = body(5.0, 22.4, 5.0);
	public static final double FIRECRACKER_WIDTH = 3.0;
	public static final double FIRECRACKER_HEIGHT = 7.0;
	public static final AABB FIRECRACKER_NORMAL_BOUNDS = body(FIRECRACKER_WIDTH, FIRECRACKER_HEIGHT, FIRECRACKER_WIDTH);
	public static final AABB FIREWORK_TUBE_LONG_BOUNDS = body(4.0, 18.0, 4.0);
	public static final AABB FIREWORK_TUBE_NORMAL_BOUNDS = body(6.0, 10.0, 6.0);
	public static final AABB FIRECRACKER_TWO_STAGE_BOUNDS = body(5.0, 11.5, 5.0);
	public static final AABB FIREWORK_TUBE_LARGE_BOUNDS = body(10.0, 15.0, 10.0);
	public static final AABB FIRECRACKER_CHAIN_BOUNDS = body(8.0, 16.0, 8.0);
	public static final AABB BIG_RED_FIRECRACKER_BOUNDS = body(6.0, 3.0, 6.0);
	public static final AABB PHYSICS_ITEM_BOUNDS = body(5.0, 5.0, 5.0);
	public static final double BASIN_WIDTH = 14.0;
	public static final double BASIN_BODY_WIDTH = 12.0;
	public static final double BASIN_HEIGHT = 6.0;
	public static final double BUCKET_WIDTH = 10.0;
	public static final double BUCKET_HEIGHT = 11.0;
	public static final float BUCKET_SCALE = 0.85F;
	public static final double BUCKET_OFFSET_Z = 2.0 / 16.0;

	public static final DeferredRegister<EntityType<?>> ENTITIES =
			DeferredRegister.create(Registries.ENTITY_TYPE, YearEcho.MOD_ID);
	public static final DeferredHolder<EntityType<?>, EntityType<FestivalChild>> FESTIVAL_CHILD = registerMiscEntity(
			"festival_child", FestivalChild::new, 0.55F, 1.25F, 8, 3);

	public static final DeferredHolder<EntityType<?>, EntityType<ThrownFirecracker>> FIRECRACKER_NORMAL = registerMiscEntity(
			"firecracker_normal", ThrownFirecracker::new, (float) FIRECRACKER_NORMAL_BOUNDS.getXsize(),
			(float) FIRECRACKER_NORMAL_BOUNDS.getYsize(), 4, 3);
	public static final DeferredHolder<EntityType<?>, EntityType<ThrownFirecracker>> FIRECRACKER_LARGE = registerMiscEntity(
			"firecracker_large", ThrownFirecracker::new, 0.375F, 0.75F, 8, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<BigRedFirecracker>> BIG_RED_FIRECRACKER = registerMiscEntity(
			"big_red_firecracker", BigRedFirecracker::new, (float) BIG_RED_FIRECRACKER_BOUNDS.getXsize(),
			(float) BIG_RED_FIRECRACKER_BOUNDS.getYsize(), 8, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<ThrownSnapCracker>> FIRECRACKER_SNAP = registerMiscEntity(
			"firecracker_snap", ThrownSnapCracker::new, 0.25F, 0.25F, 4, 10);
	public static final DeferredHolder<EntityType<?>, EntityType<RocketChairEntity>> ROCKET_CHAIR = registerMiscEntity(
			"rocket_chair", RocketChairEntity::new, 1.25F, 1.35F, 12, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<FireworkTubeEntity>> FIREWORK_TUBE_LONG = registerMiscEntity(
			"firework_tube_long", FireworkTubeEntity::new, 0.25F, 1.125F, 8, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<FireworkTubeEntity>> FIREWORK_TUBE_NORMAL = registerMiscEntity(
			"firework_tube_normal", FireworkTubeEntity::new, 0.4F, 0.65F, 8, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<FireworkTubeEntity>> FIREWORK_ROCKET = registerMiscEntity(
			"firework_rocket", FireworkTubeEntity::new, 0.3125F, 1.4F, 8, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<TwoStageFirecrackerEntity>> FIRECRACKER_TWO_STAGE = registerMiscEntity(
			"firecracker_two_stage", TwoStageFirecrackerEntity::new, 0.35F, 0.72F, 8, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<LargeFireworkTubeEntity>> FIREWORK_TUBE_LARGE = registerMiscEntity(
			"firework_tube_large", LargeFireworkTubeEntity::new, 0.65F, 0.95F, 10, 1);
	public static final DeferredHolder<EntityType<?>, EntityType<FlyingBasinEntity>> FLYING_BASIN = registerMiscEntity(
			"flying_basin", FlyingBasinEntity::new, (float) BASIN_WIDTH / 16, (float) BASIN_HEIGHT / 16, 8, 1);

	public static final DeferredHolder<EntityType<?>, EntityType<FirecrackerChainEntity>> FIRECRACKER_CHAIN = registerFirecrackerChain(
			"firecracker_chain", FIRECRACKER_CHAIN_BOUNDS);
	public static final DeferredHolder<EntityType<?>, EntityType<PhysicsItemEntity>> PHYSICS_ITEM = registerMiscEntity(
			"physics_item", PhysicsItemEntity::new, 0.32F, 0.32F, 6, 1);

	public static final DeferredHolder<EntityType<?>, EntityType<Caishen>> CAISHEN = registerMiscEntity(
			"caishen", Caishen::new, .9F, 2.25F, 10, 2);
	public static final DeferredHolder<EntityType<?>, EntityType<CaishenProjectile>> CAISHEN_PROJECTILE = registerMiscEntity(
			"caishen_projectile", CaishenProjectile::new, .38F, .38F, 6, 1);

	public static final DeferredHolder<EntityType<?>, EntityType<NianBeast>> NIAN_BEAST =
			ENTITIES.register("nian_beast", id -> EntityType.Builder.of(NianBeast::new, MobCategory.CREATURE)
					.sized(2.2F, 2.1F).clientTrackingRange(10).updateInterval(2).build(id.toString()));

	private static AABB body(double width, double height, double depth) {
		double halfWidth = width / 32.0;
		double halfDepth = depth / 32.0;
		return new AABB(-halfWidth, 0.0, -halfDepth, halfWidth, height / 16.0, halfDepth);
	}

	private static <T extends Entity> DeferredHolder<EntityType<?>, EntityType<T>> registerMiscEntity(
			String name, EntityType.EntityFactory<T> factory, float width, float height,
			int trackingRange, int updateInterval) {
		return ENTITIES.register(name, id -> EntityType.Builder.of(factory, MobCategory.MISC)
				.sized(width, height).clientTrackingRange(trackingRange).updateInterval(updateInterval)
				.build(id.toString()));
	}

	private static DeferredHolder<EntityType<?>, EntityType<FirecrackerChainEntity>> registerFirecrackerChain(
			String name, AABB bounds) {
		return registerMiscEntity(name, FirecrackerChainEntity::new,
				(float) Math.max(bounds.getXsize(), bounds.getZsize()), (float) bounds.getYsize(), 8, 1);
	}
}
