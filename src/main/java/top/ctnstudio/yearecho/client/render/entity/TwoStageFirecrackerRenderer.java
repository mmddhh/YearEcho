package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.common.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public final class TwoStageFirecrackerRenderer extends GeoEntityRenderer<TwoStageFirecrackerEntity> {
	public TwoStageFirecrackerRenderer(EntityRendererProvider.Context context) {
		super(context, new TwoStageFirecrackerModel());
		this.shadowRadius = 0.22F;
		addRenderLayer(new PyroGlowLayer<>(this));
	}

	@Override
	protected void applyRotations(
			TwoStageFirecrackerEntity animatable,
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
