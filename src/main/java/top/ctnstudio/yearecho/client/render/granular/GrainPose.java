package top.ctnstudio.yearecho.client.render.granular;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainTool;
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
		if (GrainTool.vessel(primary)) {
			carry(player, primary, main, off, secondary.isEmpty(), leftMain);
		}
		if (GrainTool.vessel(secondary)) {
			carry(player, secondary, off, main, primary.isEmpty(), !leftMain);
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

	private static void carry(Player player, ItemStack item, ModelPart arm, ModelPart other, boolean free, boolean left) {
		boolean basin = item.is(YearEchoItems.IRON_BASIN.get());
		boolean loaded = GrainSnapshot.hasLoad(item);
		boolean pouring = player.isUsingItem() && player.getUseItem() == item;
		boolean low = player.isShiftKeyDown() && !basin && player.getMainHandItem().is(YearEchoItems.BROOM.get());
		if (!loaded && !pouring && !low) {
			return;
		}
		float sign = left ? -1 : 1;
		arm.xRot = low ? -.46f : pouring ? -1.43f : -1.16f;
		arm.yRot = sign * (basin && free ? .05f : .18f);
		if (basin && free) {
			other.xRot = arm.xRot;
			other.yRot = -arm.yRot;
		}
	}
}
