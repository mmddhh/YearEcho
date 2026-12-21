package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.client.HeldItemRenderApi;
import top.ctnstudio.yearecho.common.decoration.IncenseItem;
import top.ctnstudio.yearecho.common.firework.LongFireworkTubeItem;
import top.ctnstudio.yearecho.common.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.common.item.firecracker.LighterItem;
import top.ctnstudio.yearecho.common.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.common.resource.ModParticleEffects;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public final class SparklerHand {

	public static void render(RenderHandEvent event) {
		Minecraft minecraft = Minecraft.getInstance();
		var player = minecraft.player;
		if (player == null || !HeldItemRenderApi.matchesView(minecraft, player, true)) {
			return;
		}
		var stack = event.getItemStack();
		boolean lighter = player.getItemInHand(event.getHand()).getItem() instanceof LighterItem;
		if (!lighter && stack.getItem() instanceof LighterItem) {
			event.setCanceled(true);
			return;
		}
		boolean sparkler = stack.getItem() instanceof SparklerItem;
		boolean tube = stack.getItem() instanceof LongFireworkTubeItem;
		boolean chain = stack.is(YearEchoItems.FIRECRACKER_CHAIN.get());
		if (!lighter && !chain && !tube && !sparkler && !(stack.getItem() instanceof IncenseItem)) {
			return;
		}
		event.setCanceled(true);
		HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		int side = arm == HumanoidArm.LEFT ? -1 : 1;
		float swing = (float) Math.sin(Math.PI * Math.sqrt(event.getSwingProgress()));
		PoseStack poses = event.getPoseStack();
		poses.pushPose();
		if (lighter) {
			LighterHandAnimator.render(event, player, arm, side, swing);
			poses.popPose();
			return;
		}
		if (chain) {
			poses.translate(side * (0.42 - 0.08 * swing), -0.02 - event.getEquipProgress() * 0.65, -0.88 - 0.1 * swing);
			renderArm(event, player, side, 0.07, 0.055, 0.075, 32, -60, 0.78F);
			poses.scale(0.4F, 0.4F, 0.4F);
			var tip = SparklerModel.chain.render(player, arm, true, poses, event.getMultiBufferSource(), event.getPackedLight());
			if (stack.has(YearEchoDataComponents.FUSE)) {
				FirstPersonParticleManager.syncEmitter(player, arm, ModParticleEffects.FIRECRACKER_SPARK, HeldEffects.viewPoint(tip), 0.4F);
			}
			poses.popPose();
			return;
		}
		if (tube) {
			float recoil = HeldEffects.recoil(player, arm, event.getPartialTick());
			poses.translate(side * 0.54, -0.04 - event.getEquipProgress() * 0.45, -0.14 + 0.08 * recoil);
			poses.mulPose(Axis.YP.rotationDegrees(side * 2));
			poses.mulPose(Axis.XP.rotationDegrees(-61 + recoil * 3.5F));
			poses.mulPose(Axis.ZP.rotationDegrees(side * -10));
			renderArm(event, player, side, 0.035, 0.30, -0.135, 12, 24, 0.72F);
			poses.translate(0, -0.14, 0);
			poses.scale(0.66F, 0.92F, 0.66F);
			SparklerModel.shoulderTube.draw(poses, event.getMultiBufferSource(), event.getPackedLight());
			HeldEffects.tubeMouth(player, arm, poses, true);
			poses.popPose();
			return;
		}
		boolean lit = sparkler ? SparklerItem.isLit(stack) : IncenseItem.isLit(stack);
		float time = player.tickCount + event.getPartialTick();
		float wave = sparkler && lit ? (float) Math.sin(time * 0.15F) : 0;
		poses.translate(side * (0.35 - 0.09 * swing), -0.32 - event.getEquipProgress() * 0.55, -0.62);
		poses.mulPose(Axis.ZP.rotationDegrees(side * (22 + 15 * wave + 24 * swing)));
		poses.mulPose(Axis.XP.rotationDegrees(-22 - 14 * swing - 6 * wave * wave));
		poses.scale(0.64F, 0.64F, 0.64F);
		poses.translate(0, 0.29, 0);
		var tip = SparklerModel.render(stack, player.level().getGameTime(), poses, event.getMultiBufferSource(), event.getPackedLight());
		poses.popPose();
		if (!lit) {
			return;
		}
		HeldEffects.viewPoint(tip);
		if (sparkler) {
			FirstPersonParticleManager.syncEmitter(player, arm, ModParticleEffects.SPARKLER_STAR, tip, 0.64F);
			return;
		}
		FirstPersonParticleManager.syncEmitter(player, arm, ModParticleEffects.INCENSE_FLAME, tip, 0.4F);
		FirstPersonParticleManager.syncEmitter(player, arm, ModParticleEffects.INCENSE_SMOKE, tip, 0.4F);
	}

	static void renderArm(RenderHandEvent event, LocalPlayer player, int side, double x, double y, double z,
	                      float yaw, float pitch, float scale) {
		if (player.isInvisible() || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
			return;
		}
		boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
		var poses = event.getPoseStack();
		poses.pushPose();
		poses.translate(side * x, y, z);
		poses.mulPose(Axis.YP.rotationDegrees(side * yaw));
		poses.mulPose(Axis.XP.rotationDegrees(pitch));
		poses.mulPose(Axis.YP.rotationDegrees(180));
		poses.scale(scale, scale, scale);
		poses.translate(side * (slim ? 5.5 : 6.0) / 16.0, -(slim ? 11.0 : 10.5) / 16.0, 0.0);
		if (side < 0) {
			renderer.renderLeftHand(poses, event.getMultiBufferSource(), event.getPackedLight(), player);
		} else {
			renderer.renderRightHand(poses, event.getMultiBufferSource(), event.getPackedLight(), player);
		}
		poses.popPose();
	}

	public static void renderFuse(LocalPlayer player, ItemStack stack, ItemDisplayContext display, boolean left, PoseStack poses) {
		if (!stack.has(YearEchoDataComponents.FUSE) || !FirecrackerItem.isThrowable(stack)) {
			return;
		}
		var client = Minecraft.getInstance();
		if (!HeldEffects.matchesView(client, player, true)) {
			return;
		}
		var model = client.getItemRenderer().getModel(stack, player.level(), player, player.getId() + display.ordinal());
		poses.pushPose();
		model.applyTransform(display, poses, left);
		// 生成的物品贴图位于居中的 16 像素方形面片上，引线尖端与投掷模型的位置不同。
		Vector3f tip = stack.is(YearEchoItems.FIRECRACKER_LARGE.get()) ? new Vector3f(7.5F, 7.5F, 0.5F)
				: stack.is(YearEchoItems.FIRECRACKER_MATCH.get()) ? new Vector3f(-4.5F, -1.5F, 0.5F)
				: new Vector3f(5.5F, 4.5F, 0.5F);
		poses.last().pose().transformPosition(tip.div(16));
		poses.popPose();
		FirstPersonParticleManager.syncEmitter(player, left ? HumanoidArm.LEFT : HumanoidArm.RIGHT,
				ModParticleEffects.FIRECRACKER_SPARK, HeldEffects.viewPoint(tip), 0.4F);
	}
}
