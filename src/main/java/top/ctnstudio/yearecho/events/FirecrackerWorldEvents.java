package top.ctnstudio.yearecho.events;

import top.ctnstudio.yearecho.server.firecracker.ChainIgnition;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.decoration.HomeDecoration;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.world.block.firework.ShowBlock;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainClear;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerPropItem;
import top.ctnstudio.yearecho.world.item.firecracker.SnapCrackerItem;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.physics.BasinContacts;
import top.ctnstudio.yearecho.server.physics.BasinProgress;
import top.ctnstudio.yearecho.server.physics.BlastPhysics;
import top.ctnstudio.yearecho.server.physics.EntityMotion;
import top.ctnstudio.yearecho.server.physics.PropTicks;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerScheduler;
import top.ctnstudio.yearecho.server.firecracker.PotTransfer;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.UUID;

@SuppressWarnings("deprecation")
@EventBusSubscriber(modid = YearEcho.MOD_ID)
public class FirecrackerWorldEvents {
	private static final float MIN_BOW_POWER = 0.15F;
	private static final float BOW_LAUNCH_MULTIPLIER = 2.6F;

	@SubscribeEvent
	public static void arrowLoose(ArrowLooseEvent event) {
		Player player = event.getEntity();
		ItemStack offhand = player.getOffhandItem();
		boolean isFirecracker = FirecrackerItem.isThrowable(offhand);
		boolean isSnapCracker = offhand.getItem() instanceof SnapCrackerItem;
		if (!isFirecracker && !isSnapCracker) {
			return;
		}
		float power = BowItem.getPowerForTime(event.getCharge());
		if (power < MIN_BOW_POWER) {
			return;
		}
		event.setCanceled(true);
		Level level = event.getLevel();
		if (!(level instanceof ServerLevel server)) {
			return;
		}
		ItemStack ammo = offhand.copyWithCount(1);
		Holder<Enchantment> flame = server.registryAccess()
				.lookupOrThrow(Registries.ENCHANTMENT)
				.getOrThrow(Enchantments.FLAME);
		boolean flameShot = false;
		if (isFirecracker && !ammo.has(YearEchoDataComponents.FUSE.get())) {
			if (FirecrackerItem.isMatchCracker(ammo)) {
				ammo.set(YearEchoDataComponents.FUSE.get(),
						FuseState.ignite(server, player.getUUID(), FuseState.MATCH_CRACKER_DURATION));
			} else {
				if (EnchantmentHelper.getItemEnchantmentLevel(flame, event.getBow()) > 0) {
					flameShot = ammo.is(YearEchoItems.FIRECRACKER_NORMAL.get());
					ammo.set(YearEchoDataComponents.FUSE.get(), FuseState.ignite(server, player.getUUID()));
				}
			}
			if (ammo.has(YearEchoDataComponents.FUSE.get())) {
				YearEchoSounds.ignite(server, player);
			}
		}
		boolean spawned;
		if (isFirecracker) {
			ThrownFirecracker thrown = new ThrownFirecracker(FirecrackerItem.projectileType(ammo), server);
			thrown.setOwner(player);
			thrown.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
			thrown.setItem(ammo);
			thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
					power * BOW_LAUNCH_MULTIPLIER, 0.5F);
			spawned = server.addFreshEntity(thrown);
			if (spawned) {
				thrown.checkFuse(server);
			}
		} else {
			ThrownSnapCracker snap = new ThrownSnapCracker(YearEchoEntityTypes.FIRECRACKER_SNAP.get(), server);
			snap.setOwner(player);
			snap.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
			snap.setItem(ammo);
			snap.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
					power * BOW_LAUNCH_MULTIPLIER, 0.5F);
			spawned = server.addFreshEntity(snap);
		}
		if (spawned) {
			if (FuseStackUtil.explosiveFuse(ammo) != null && FuseStackUtil.explosiveFuse(offhand) == null) {
				PyroProgress.lit(server, player.getUUID());
			}
			FuseIgnitionUtil.consumeLaunched(player, offhand);
			EquipmentSlot bowSlot = player.getMainHandItem() == event.getBow()
					? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			event.getBow().hurtAndBreak(1, player, bowSlot);
			server.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F,
					1.0F / (server.getRandom().nextFloat() * 0.4F + 1.2F) + power * 0.5F);
			if (player instanceof ServerPlayer serverPlayer) {
				YearEchoCriteriaTriggers.BOW_SHOT.get().trigger(serverPlayer);
				if (flameShot) {
					FestivalProgress.trigger(serverPlayer, "flame_bow_auto_ignite");
				}
			}
		}
	}

	@SubscribeEvent
	public static void registerCommands(RegisterCommandsEvent event) {
		GrainClear.register(event);
	}

	@SubscribeEvent
	public static void projectileImpact(ProjectileImpactEvent event) {
		NianEvents.impact(event);
		if (!event.isCanceled()) {
			GrainMessage.snowImpact(event);
		}
	}

	public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (!event.getEntity().isShiftKeyDown() && event.getItemStack().is(YearEchoItemTags.FIRECRACKERS)
				&& event.getLevel().getBlockState(event.getPos()).is(Blocks.DECORATED_POT)) {
			if (event.getItemStack().has(YearEchoDataComponents.FUSE.get())) {
				if (event.getLevel() instanceof ServerLevel server) {
					PotTransfer.placeLit(server, event.getPos(), event.getEntity(), event.getItemStack());
				}
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.SUCCESS);
			}
			return;
		}
		if (ShowBlock.interact(event.getLevel(), event.getPos(), event.getEntity(), event.getHand())) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.SUCCESS);
			return;
		}
		if (event.getItemStack().getItem() instanceof PaperItem paper) {
			Block support = event.getLevel().getBlockState(event.getPos()).getBlock();
			if (support instanceof DoorBlock || support instanceof TrapDoorBlock
					|| (paper.getBlock() == YearEchoBlocks.FU.get() || paper.getBlock() == YearEchoBlocks.CAISHEN_PRINT.get())
					&& HomeDecoration.chestFront(event.getLevel().getBlockState(event.getPos()), event.getHitVec().getDirection())) {
				event.setUseBlock(TriState.FALSE);
				return;
			}
		}
		if (IncenseItem.interact(event.getLevel(), event.getPos(), event.getEntity(), event.getHand())) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.SUCCESS);
			return;
		}
		Player player = event.getEntity();
		if (event.getItemStack().getItem() instanceof FirecrackerPropItem && !player.isShiftKeyDown()
				&& !player.getOffhandItem().is(Tags.Items.SLIME_BALLS)) {
			return;
		}
		InteractionResult result = PropPlacement.place(player, event.getHand(), event.getHitVec());
		if (result != InteractionResult.PASS) {
			event.setCanceled(true);
			event.setCancellationResult(result);
		}
	}

	public static void entityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
		Entity target = event.getTarget();
		EntityHitResult hit = new EntityHitResult(target, target.position().add(event.getLocalPos()));
		InteractionResult result = PropPlacement.place(event.getEntity(), event.getHand(), hit);
		if (result != InteractionResult.PASS) {
			event.setCanceled(true);
			event.setCancellationResult(result == InteractionResult.FAIL && event.getLevel().isClientSide
					? InteractionResult.CONSUME
					: result);
		}
	}

	@SubscribeEvent
	public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
		if (!(event.getLevel() instanceof ServerLevel server)) return;

		Explosion explosion = event.getExplosion();
		BasinProgress.beforeBlast(server, explosion);
		ServerPlayer launcher = BlastPhysics.apply(server, explosion, event.getAffectedEntities());
		PyroProgress.chain(server, explosion, launcher == null ? null : launcher.getUUID(),
				owner -> ChainIgnition.detonate(server, explosion.center(), explosion.radius(),
						explosion.getDirectSourceEntity(), owner, event.getAffectedBlocks(), event.getAffectedEntities(), true));
		BasinProgress.afterBlast(server, explosion);
	}

	public static void applyBigRedBlast(ServerLevel server, BigRedFirecracker source, BlastField field,
			double radius, @Nullable UUID owner) {
		ChainIgnition.applyBigRedBlast(server, source, field, radius, owner);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onExplosionKnockback(ExplosionKnockbackEvent event) {
		if (event.getLevel() instanceof ServerLevel && event.getAffectedEntity() instanceof FireworkCarrierEntity firework
				&& event.getExplosion().getDirectSourceEntity() instanceof PrimedTnt tnt && firework.hasTntImpulse(tnt)) {
			event.setKnockbackVelocity(Vec3.ZERO);
		}
	}

	@SubscribeEvent
	public static void chunkLoaded(ChunkEvent.Load event) {
		if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
			FirecrackerScheduler.chunkLoaded(level, chunk.getPos());
		}
	}

	@SubscribeEvent
	public static void chunkUnloaded(ChunkEvent.Unload event) {
		if (event.getLevel() instanceof ServerLevel level) {
			FirecrackerScheduler.chunkUnloaded(level, event.getChunk().getPos());
		}
	}

	@SubscribeEvent
	public static void fireworkDamage(LivingDamageEvent.Post event) {
		NianEvents.fall(event);
		if (event.getEntity() instanceof ServerPlayer player && event.getEntity().level() instanceof ServerLevel level
				&& event.getNewDamage() > 0 && (event.getSource().is(DamageTypeTags.IS_EXPLOSION)
				|| event.getSource().is(DamageTypes.FIREWORKS))) {
			PyroProgress.blastDamage(level, player);
		}
		if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0
				&& event.getSource().is(DamageTypeTags.IS_FALL)) {
			BasinProgress.fallDamage(player);
		}
	}

	@SubscribeEvent
	public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			PyroProgress.claim(player);
		}
	}

	public static void itemJoined(EntityJoinLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof PrimedTnt tnt) {
			PyroProgress.tntJoined(level, tnt);
		}
		if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity item) {
			FirecrackerScheduler.itemJoined(level, item);
		}
	}

	public static void afterServerEntityTick(EntityTickEvent.Post event) {
		Entity entity = event.getEntity();
		if (!(entity.level() instanceof ServerLevel level)) return;

		EntityMotion.afterEntityTick(entity);
		if (entity instanceof ItemEntity item) {
			PotTransfer.dropped(level, item);
			FirecrackerScheduler.itemTicked(level, item);
		}
		if (entity instanceof PrimedTnt tnt && BasinContacts.hasProps(level)) {
			FlyingBasinEntity.updateTntBasins(level, tnt);
		}
	}

	@SubscribeEvent
	public static void levelUnloaded(LevelEvent.Unload event) {
		if (event.getLevel() instanceof ServerLevel server) {
			PropTicks.levelUnloaded(server);
			BasinContacts.levelUnloaded(server);
			FirecrackerScheduler.levelUnloaded(server);
			EntityMotion.levelUnloaded(server);
		} else {
			if (event.getLevel() instanceof Level level) {
				BasinContacts.levelUnloaded(level);
			}
		}
	}

	@SubscribeEvent
	public static void serverStopped(ServerStoppedEvent event) {
		FirecrackerScheduler.serverStopped(event.getServer());
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void serverTick(ServerTickEvent.Post event) {
		EntityMotion.afterServerTick(event.getServer());
		FirecrackerScheduler.serverTick(event.getServer());
	}

	@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.DEDICATED_SERVER)
	public static class DedicatedServer {
		@SubscribeEvent
		public static void entityTick(EntityTickEvent.Post event) {
			afterServerEntityTick(event);
		}
	}
}
