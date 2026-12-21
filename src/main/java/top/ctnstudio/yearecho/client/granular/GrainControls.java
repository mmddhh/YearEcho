package top.ctnstudio.yearecho.client.granular;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.client.render.granular.GranularPass;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainTool;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepArea;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepPath;
import top.ctnstudio.yearecho.registry.YearEchoItems;

@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.CLIENT)
public final class GrainControls {
	private static boolean adjustable(ItemStack stack) {
		return stack.is(YearEchoItems.BROOM.get()) || stack.is(YearEchoItems.GRAIN_SHOVEL.get());
	}

	@SubscribeEvent
	public static void resize(InputEvent.MouseScrollingEvent event) {
		var client = Minecraft.getInstance();
		if (client.player == null || client.screen != null || !Screen.hasControlDown() || event.getScrollDeltaY() == 0) {
			return;
		}
		boolean offhand = !adjustable(client.player.getMainHandItem());
		ItemStack tool = offhand ? client.player.getOffhandItem() : client.player.getMainHandItem();
		if (!adjustable(tool)) {
			return;
		}
		int size = Math.clamp(GrainTool.size(tool) + (event.getScrollDeltaY() > 0 ? 1 : -1), 0, 10);
		GrainTool.configure(tool, size);
		PacketDistributor.sendToServer(new GrainMessage(size, offhand));
		client.player.displayClientMessage(GrainTool.settings(tool), true);
		event.setCanceled(true);
	}

	public static void toss(InputEvent.InteractionKeyMappingTriggered event) {
		var client = Minecraft.getInstance();
		if (!event.isAttack() || client.player == null || !client.player.getMainHandItem().is(YearEchoItems.GRAIN_SHOVEL.get())) {
			return;
		}
		event.setCanceled(true);
		event.setSwingHand(true);
		PacketDistributor.sendToServer(new GrainMessage(GrainMessage.THROW, false));
	}

	@SubscribeEvent
	public static void preview(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
			return;
		}
		var client = Minecraft.getInstance();
		var player = client.player;
		if (player == null || client.screen != null || player.isSpectator() || client.options.hideGui
				|| !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		var tool = player.getMainHandItem().getItem() instanceof GrainTool ? player.getMainHandItem() : player.getOffhandItem();
		if (!tool.is(YearEchoItems.BROOM.get())) {
			return;
		}
		var poses = event.getPoseStack();
		Vec3 camera = event.getCamera().getPosition();
		poses.pushPose();
		float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
		var path = GranularPass.stroke(player);
		if (path == null) {
			path = new SweepPath(SweepPath.target(player, hit.getLocation(), partial), Vec3.directionFromRotation(0, player.getYRot()),
					GrainTool.radius(tool), player.isShiftKeyDown(), player.getMainArm() == HumanoidArm.LEFT);
		}
		Vec3 relative = path.center().subtract(camera);
		var buffers = client.renderBuffers().bufferSource();
		var type = RenderType.debugQuads();
		var area = new SweepArea(client.level, path.center(), path.radius(), player.getYRot(), path.gather());
		poses.translate(relative.x, relative.y, relative.z);
		var preview = new SweepPreview(poses, buffers.getBuffer(type), area);
		preview.draw(client.level, area);
		preview.trail(client.level, area, path, GranularPass.strokePhase(player, partial));
		buffers.endBatch(type);
		poses.popPose();
	}
}
