package top.ctnstudio.yearecho.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.common.gameplay.festival.NianEncounter;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

import java.util.List;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class NianEvents {
	private NianEvents() {
	}

	@SubscribeEvent
	public static void meal(LivingEntityUseItemEvent.Finish event) {
		if (event.getEntity() instanceof ServerPlayer player && event.getItem().is(YearEchoItems.DUMPLING.get())) {
			NianEncounter.ateDumpling(player);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void consume(LivingEntityUseItemEvent.Start event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		if (event.getHand() == InteractionHand.MAIN_HAND && locked(player)) {
			event.setCanceled(true);
		} else if (edible(event.getItem()) && nearby(player).stream().anyMatch(NianBeast::cooking)) {
			event.setDuration(Math.max(1, event.getDuration() / 2));
		}
	}

	@SubscribeEvent
	public static void steal(LivingEntityUseItemEvent.Tick event) {
		if (!(event.getEntity() instanceof ServerPlayer player) || event.getDuration() > 2 || !edible(event.getItem())) {
			return;
		}
		List<NianBeast> nearby = nearby(player);
		if (nearby.stream().anyMatch(NianBeast::cooking) || nearby.stream().noneMatch(beast -> beast.steal(player))) {
			return;
		}
		ItemStack stack = player.getUseItem();
		boolean bottle = stack.is(Items.POTION);
		player.stopUsingItem();
		// 原版在此钩子之后还会将计数减一，使其最终归零。
		event.setDuration(2);
		if (!player.isCreative()) {
			stack.shrink(1);
			if (bottle) {
				player.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
			}
		}
	}

	private static boolean edible(ItemStack stack) {
		return stack.getUseAnimation() == UseAnim.EAT || stack.getUseAnimation() == UseAnim.DRINK;
	}

	private static List<NianBeast> nearby(ServerPlayer player) {
		return player.level().getEntitiesOfClass(NianBeast.class, player.getBoundingBox().inflate(10), NianBeast::wild);
	}

	private static boolean locked(ServerPlayer player) {
		return !player.isCreative() && !player.isSpectator() && !player.level().getEntitiesOfClass(NianBeast.class,
				player.getBoundingBox().inflate(18), NianBeast::bombing).isEmpty();
	}

	private static boolean blocked(PlayerInteractEvent event) {
		return event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player && locked(player);
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
		if (blocked(event)) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (blocked(event)) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
		if (blocked(event)) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void entityInteract(PlayerInteractEvent.EntityInteract event) {
		if (blocked(event)) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void entityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
		if (blocked(event)) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void attack(AttackEntityEvent event) {
		if (event.getEntity() instanceof ServerPlayer player && locked(player)) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent
	public static void impact(ProjectileImpactEvent event) {
		if (!(event.getProjectile() instanceof Snowball ball) || !(ball.level() instanceof ServerLevel level)) {
			return;
		}
		Vec3 point = event.getRayTraceResult().getLocation();
		if (ball.getOwner() instanceof NianBeast beast) {
			if (ball.getItem().is(YearEchoItems.FIRECRACKER_NORMAL.get())) {
				beast.impact(level, point);
				event.setCanceled(true);
				ball.discard();
			} else if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer) {
				beast.playSound(SoundEvents.FOX_AMBIENT, 1, 1.6F);
			}
		} else if (ball.getItem().is(YearEchoItems.SKY_MONKEY.get()) && ball.getOwner() instanceof ServerPlayer player) {
			level.sendParticles(ParticleTypes.FIREWORK, point.x, point.y, point.z, 18, 0.4, 0.4, 0.4, 0.12);
			for (NianBeast beast : level.getEntitiesOfClass(NianBeast.class, new AABB(point, point).inflate(3))) {
				beast.interruptLaunch(player);
			}
			ball.playSound(YearEchoSounds.FIREWORK_BURST.get(), 1, 1.3F);
			event.setCanceled(true);
			ball.discard();
		}
	}

	public static void fall(LivingDamageEvent.Post event) {
		if (event.getNewDamage() <= 0 || !event.getSource().is(DamageTypeTags.IS_FALL)) {
			return;
		}
		var victim = event.getEntity();
		for (NianBeast beast : victim.level().getEntitiesOfClass(NianBeast.class, victim.getBoundingBox().inflate(48))) {
			beast.landed(victim);
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void harvest(BlockDropsEvent event) {
		if (!(event.getBreaker() instanceof ServerPlayer player) || player.isCreative()) {
			return;
		}
		var state = event.getState();
		boolean wart = state.is(Blocks.NETHER_WART) && state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
		if (!wart && (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state))) {
			return;
		}
		var pos = event.getPos();
		ServerLevel level = player.serverLevel();
		if (level.getEntitiesOfClass(NianBeast.class, new AABB(pos).inflate(48), beast -> beast.snowingAt(pos)).isEmpty()) {
			return;
		}
		// 原版作物使用 binomial_with_bonus_count。额外增加两次试验，保留原工具和原有掉落物。
		int count = 0;
		if (wart) {
			count = level.getRandom().nextInt(3);
		} else {
			for (int i = 0; i < 2; i++) {
				if (level.getRandom().nextFloat() < 0.5714286F) {
					count++;
				}
			}
		}
		if (count == 0) {
			return;
		}
		var seed = state.is(Blocks.WHEAT) ? Items.WHEAT_SEEDS : state.is(Blocks.BEETROOTS) ? Items.BEETROOT_SEEDS : state.getBlock().asItem();
		event.getDrops().add(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(seed, count)));
	}
}
