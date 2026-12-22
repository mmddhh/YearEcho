package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.common.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public class LargeFireworkTubeRenderer extends GeoEntityRenderer<LargeFireworkTubeEntity> {
	public LargeFireworkTubeRenderer(EntityRendererProvider.Context context) {
		super(context, new FuseGeoModel<>("firework_tube_large"));
		this.shadowRadius = 0.4F;
		addRenderLayer(new PyroGlowLayer<>(this));
	}

	@Override
	protected void applyRotations(
			LargeFireworkTubeEntity animatable,
			PoseStack poseStack,
			float ageInTicks,
			float rotationYaw,
			float partialTick,
			float nativeScale) {
		double pivot = EntityContactBoxes.pivotY(animatable);
		poseStack.translate(0.0, pivot, 0.0);
		poseStack.mulPose(EntityContactBoxes.rotation(animatable, partialTick));
		poseStack.translate(0.0, -pivot, 0.0);
	}
}
