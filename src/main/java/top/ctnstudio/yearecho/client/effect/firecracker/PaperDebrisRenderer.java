package top.ctnstudio.yearecho.client.effect.firecracker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public final class PaperDebrisRenderer {
	private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

	private PaperDebrisRenderer() {
	}

	public static void render(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		var scraps = PaperDebris.visibleIn(client.level);
		if (scraps.isEmpty()) {
			return;
		}
		float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
		Vec3 camera = event.getCamera().getPosition();
		RenderType type = RenderType.entityTranslucent(WHITE, false);
		var buffers = client.renderBuffers().bufferSource();
		VertexConsumer vertices = buffers.getBuffer(type);
		for (PaperScrap scrap : scraps) {
			if (PaperDebris.visible(scrap, camera)) {
				draw(event.getPoseStack().last(), vertices, scrap, camera, partial);
			}
		}
		buffers.endBatch(type);
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer vertices, PaperScrap scrap, Vec3 camera, float partial) {
		Vec3 center = scrap.previous.lerp(scrap.position, partial).subtract(camera).add(0, scrap.lift, 0);
		double yaw = scrap.oldYaw + (scrap.yaw - scrap.oldYaw) * partial;
		double tilt = scrap.oldTilt + (scrap.tilt - scrap.oldTilt) * partial;
		float scale = scrap.drawScale(partial);
		double sin = Math.sin(yaw), cos = Math.cos(yaw);
		Vec3 length = new Vec3(cos * Math.cos(tilt), Math.sin(tilt), sin * Math.cos(tilt)).scale(scale * scrap.halfLength);
		Vec3 width = new Vec3(sin, 0, -cos).scale(scale * scrap.halfWidth);
		Vec3 normal = new Vec3(-cos * Math.sin(tilt), Math.cos(tilt), -sin * Math.sin(tilt));
		if (normal.y < 0) {
			normal = normal.scale(-1);
		}
		Vec3 end = center.add(length);
		Vec3 start = center.subtract(length);
		Vec3 fold = center.add(normal.scale(scrap.bend() * length.length()));
		face(pose, vertices, start, fold, width, normal, scrap);
		face(pose, vertices, fold, end, width, normal, scrap);
	}

	private static void face(PoseStack.Pose pose, VertexConsumer vertices, Vec3 start, Vec3 end, Vec3 width, Vec3 normal, PaperScrap scrap) {
		vertex(pose, vertices, start.subtract(width), normal, scrap);
		vertex(pose, vertices, end.subtract(width), normal, scrap);
		vertex(pose, vertices, end.add(width), normal, scrap);
		vertex(pose, vertices, start.add(width), normal, scrap);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer vertices, Vec3 point, Vec3 normal, PaperScrap scrap) {
		int color = scrap.color;
		vertices.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
				.setColor(color >> 16, color >> 8 & 255, color & 255, 255)
				.setUv(0.125F, 0.125F)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(scrap.light)
				.setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
	}
}
