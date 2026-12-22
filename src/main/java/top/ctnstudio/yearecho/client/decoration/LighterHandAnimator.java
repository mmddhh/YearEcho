package top.ctnstudio.yearecho.client.decoration;

import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import top.ctnstudio.yearecho.common.item.firecracker.LighterItem;
import top.ctnstudio.yearecho.common.resource.ModParticleEffects;

import java.util.EnumMap;

final class LighterHandAnimator {
	private static final EnumMap<InteractionHand, LighterHandAnimator> HANDS = new EnumMap<>(InteractionHand.class);
	private final int slot;
	private final HumanoidArm arm;
	private final float start;
	private boolean opened;
	private boolean lit;

	private LighterHandAnimator(int slot, HumanoidArm arm, float start) {
		this.slot = slot;
		this.arm = arm;
		this.start = start;
	}

	static void tick(LocalPlayer player) {
		HANDS.entrySet().removeIf(entry -> {
			var hand = entry.getKey();
			var state = entry.getValue();
			if (player.getItemInHand(hand).getItem() instanceof LighterItem
					&& (hand != InteractionHand.MAIN_HAND || state.slot == player.getInventory().selected)) {
				return false;
			}
			FirstPersonParticleManager.stopEffect(state.arm, ModParticleEffects.LIGHTER_FLAME);
			return true;
		});
	}

	static void clear() {
		HANDS.clear();
	}

	static void render(RenderHandEvent event, LocalPlayer player, HumanoidArm arm, int side, float swing) {
		var hand = event.getHand();
		float now = player.tickCount + event.getPartialTick();
		int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : -1;
		var state = HANDS.get(hand);
		if (state == null || state.slot != slot || state.arm != arm) {
			FirstPersonParticleManager.stopHand(arm);
			if (state != null && state.arm != arm) {
				FirstPersonParticleManager.stopEffect(state.arm, ModParticleEffects.LIGHTER_FLAME);
			}
			state = new LighterHandAnimator(slot, arm, now);
			HANDS.put(hand, state);
		}
		// 甩腕、开盖声和火焰共用以秒为单位的时间轴。跨帧越过触发点时，音效仍只播放一次。
		float elapsed = (now - state.start) / 20;
		if (elapsed >= 0.15F && !state.opened) {
			player.playNotifySound(SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.25F, 1.65F);
			state.opened = true;
		}
		if (elapsed >= 0.30F && !state.lit) {
			player.playNotifySound(SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 0.45F, 1.25F);
			state.lit = true;
		}

		float raise = 1 - (float) Math.pow(1 - Mth.clamp(elapsed / 0.12F, 0, 1), 3);
		float flick = Mth.clamp((elapsed - 0.12F) / 0.08F, 0, 1);
		float snap = Mth.clamp((elapsed - 0.20F) / 0.08F, 0, 1);
		float settle = Mth.clamp((elapsed - 0.28F) / 0.14F, 0, 1);
		float strike = Mth.sin(Mth.clamp((elapsed - 0.30F) / 0.06F, 0, 1) * Mth.PI);
		float idle = Mth.clamp((elapsed - 0.42F) / 0.13F, 0, 1);
		float roll = -14 * raise + 42 * flick - 20 * snap - 4 * settle;
		float pitch = 10 * raise - 28 * flick + 14 * snap - 2 * settle - 5 * strike - 12 * swing * idle;
		float lid = 36.67F * flick * flick + 90.33F * snap - 4.5F * settle * (2 - settle);
		var poses = event.getPoseStack();
		poses.translate(side * (0.34 + 0.05 * (flick - settle)), -0.48 + 0.26 * raise + 0.008 * idle * Mth.sin(now * 0.08F),
				-0.52 - 0.10 * raise + 0.04 * settle - 0.07 * swing * idle);
		poses.mulPose(Axis.YP.rotationDegrees(side * -18));
		poses.mulPose(Axis.XP.rotationDegrees(pitch));
		poses.mulPose(Axis.ZP.rotationDegrees(side * roll));
		SparklerHand.renderArm(event, player, side, 0.055, -0.075, 0.075, 24, -52, 0.7F);
		poses.scale(0.78F, 0.78F, 0.78F);
		LighterModel.alignGrip(poses, side);
		var tip = LighterModel.render(poses, event.getMultiBufferSource(), event.getPackedLight(), lid);
		if (state.lit) {
			FirstPersonParticleManager.syncEmitter(player, arm, ModParticleEffects.LIGHTER_FLAME,
					HeldEffects.worldPoint(tip), 0.24F, poses, true);
		}
	}
}
