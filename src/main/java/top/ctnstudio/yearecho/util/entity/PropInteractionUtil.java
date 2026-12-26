package top.ctnstudio.yearecho.util.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.util.function.Consumer;

public class PropInteractionUtil {
	public static InteractionResult tryWaxOrUnwax(
			Entity entity,
			Player player,
			InteractionHand hand,
			boolean coated, Consumer<Boolean> stateSetter) {
		if (entity.isRemoved() || player.isSpectator()) {
			return InteractionResult.PASS;
		}
		ItemStack held = player.getItemInHand(hand);
		boolean waxing = held.is(Items.HONEYCOMB);
		if (waxing ? coated : !coated || !FirecrackerWaterproof.isUnwaxTool(held)) {
			return InteractionResult.PASS;
		}
		if (entity.level() instanceof ServerLevel server) {
			stateSetter.accept(waxing);
			if (waxing) {
				held.consume(1, player);
			} else {
				held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
			}
			server.playSound(null, entity.getX(), entity.getY(), entity.getZ(), waxing ? SoundEvents.HONEYCOMB_WAX_ON : SoundEvents.AXE_WAX_OFF, SoundSource.BLOCKS, 1.0F, 1.0F);
			server.sendParticles(waxing ? ParticleTypes.WAX_ON : ParticleTypes.WAX_OFF, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(), 8, 0.25, 0.25, 0.25, 0.0);
		}
		return InteractionResult.sidedSuccess(entity.level().isClientSide);
	}

	public static boolean canRecover(Player player, InteractionHand hand) {
		return !player.isSpectator() && player.isShiftKeyDown() && hasEmptyInteractionHand(player, hand);
	}

	public static boolean hasEmptyInteractionHand(Player player, InteractionHand hand) {
		return player.getItemInHand(hand).isEmpty() && (hand == InteractionHand.MAIN_HAND || player.getMainHandItem().isEmpty());
	}

	public static boolean hasPendingOffhandIgnition(Player player, InteractionHand hand) {
		return hand == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty() && FuseIgnitionUtil.isIgniter(player.getOffhandItem());
	}

	public static InteractionResult recover(
			Entity prop,
			Player player,
			InteractionHand hand,
			ItemStack item,
			SoundEvent sound,
			float volume, float pitch) {
		if (!player.isShiftKeyDown() && prop instanceof PhysicsPropEntity body) {
			return PropPlacement.tryStandUpright(body, player, hand);
		}
		if (prop.isRemoved() || !canRecover(player, hand)) {
			return InteractionResult.PASS;
		}
		if (prop.level() instanceof ServerLevel server) {
			prop.discard();
			if (!player.getAbilities().instabuild) {
				player.setItemInHand(hand, item);
			}
			server.playSound(null, prop.getX(), prop.getY(), prop.getZ(), sound, SoundSource.BLOCKS, volume, pitch);
		}
		return InteractionResult.sidedSuccess(prop.level().isClientSide);
	}

	public static void breakByPlayer(
			Entity prop,
			Player player,
			ItemStack item,
			SoundEvent sound,
			float volume, float pitch) {
		if (!(prop.level() instanceof ServerLevel server)
				|| prop.isRemoved()
				|| player.isSpectator()
				|| prop.isInvulnerableTo(server.damageSources().playerAttack(player))) {
			return;
		}
		if (!player.mayBuild()) {
			return;
		}
		if (!player.getAbilities().instabuild) {
			prop.spawnAtLocation(item);
		}
		server.playSound(null, prop.getX(), prop.getY(), prop.getZ(), sound, SoundSource.BLOCKS, volume, pitch);
		prop.discard();
	}
}
