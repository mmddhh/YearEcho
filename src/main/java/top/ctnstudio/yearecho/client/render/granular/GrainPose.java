package top.ctnstudio.yearecho.client.render.granular;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.registry.YearEchoItems;

/**
 * 在原版手臂动画完成后、ItemInHandLayer 确定世界空间握持点之前应用。
 */
public final class GrainPose {
	private GrainPose() {
	}

	public static void animate(Player player, ModelPart left, ModelPart right, ModelPart body, float time, float pitch) {
		if (player.isSwimming() || player.isFallFlying() || player.isSleeping()) {
			return;
		}
		boolean leftMain = player.getMainArm() == HumanoidArm.LEFT;
		ModelPart main = leftMain ? left : right;
		ModelPart off = leftMain ? right : left;
		ItemStack primary = player.getMainHandItem(), secondary = player.getOffhandItem();
		if (player.isShiftKeyDown() && primary.is(YearEchoItems.BROOM.get()) && secondary.is(YearEchoItems.DUSTPAN.get())) {
			off.xRot = -.46f;
			off.yRot = leftMain ? -.18f : .18f;
		}
		if (player.isUsingItem() && player.getUseItem().is(YearEchoItems.GRAIN_SHOVEL.get())) {
			main.xRot = -1.2f + (float) Math.toRadians(pitch * .65);
			main.yRot = leftMain ? -.14f : .14f;
		}
		var path = GranularPass.stroke(player);
		if (path == null) {
			return;
		}
		double phase = GranularPass.strokePhase(player, time - player.tickCount);
		double progress = phase > 1 ? (1.25 - phase) * 4 : phase;
		float arc = (float) ((path.reversed() ? -1 : 1) * (progress - .5));
		ModelPart brush = primary.is(YearEchoItems.BROOM.get()) ? main : off;
		body.yRot += arc * .58f;
		brush.xRot = -.86f + (float) Math.toRadians(pitch * .3) - (phase > 1 ? .32f : 0);
		brush.yRot = arc * 1.35f;
		if (path.gather() && secondary.is(YearEchoItems.DUSTPAN.get())) {
			body.xRot = Math.max(.72f, body.xRot);
			off.xRot = -.42f;
			off.yRot = leftMain ? -.35f : .35f;
		}
	}
}
