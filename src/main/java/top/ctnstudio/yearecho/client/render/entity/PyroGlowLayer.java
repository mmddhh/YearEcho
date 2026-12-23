package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import top.ctnstudio.yearecho.client.decoration.PyroVisuals;
import top.ctnstudio.yearecho.common.entity.firework.IPyroAnimatable;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

class PyroGlowLayer<T extends Entity & IPyroAnimatable> extends GeoRenderLayer<T> {
	PyroGlowLayer(GeoRenderer<T> renderer) {
		super(renderer);
	}

	@Override
	public void render(PoseStack poses, T entity, BakedGeoModel model, RenderType type, MultiBufferSource buffers,
	                   VertexConsumer vertices, float partial, int light, int overlay) {
		if (!entity.isPyroActive() || entity.isInvisible()) return;
		var frame = PyroVisuals.evaluate(entity.pyroVisualKey(), entity.remainingFuseTicks(partial), entity.tickCount + partial);
		var base = getTextureResource(entity);
		var glow = base.withPath(path -> path.replace(".png", "_glow.png"));
		boolean mask = Minecraft.getInstance().getResourceManager().getResource(glow).isPresent();
		var pass = mask ? RenderType.eyes(glow) : RenderType.entityTranslucentEmissive(base);
		var chair = entity instanceof RocketChairEntity ? model.getBone("chair").orElseThrow() : null;
		if (chair != null) {
			chair.setHidden(true);
		}
		try {
			renderer.reRender(model, poses, buffers, entity, pass, buffers.getBuffer(pass), partial, LightTexture.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, mask ? 0xff000000 | frame.additive() : frame.color());
		} finally {
			if (chair != null) {
				chair.setHidden(false);
			}
		}
	}
}
