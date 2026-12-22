package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.common.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public class FireworkTubeRenderer extends GeoEntityRenderer<FireworkTubeEntity> {
	public FireworkTubeRenderer(EntityRendererProvider.Context context) {
		this(context, "firework_tube_normal");
	}

	public FireworkTubeRenderer(EntityRendererProvider.Context context, String model) {
		super(context, new FuseGeoModel<>(model));
		this.shadowRadius = 0.25F;
		addRenderLayer(new PyroGlowLayer<>(this));
	}

	@Override
	protected void applyRotations(
			FireworkTubeEntity animatable,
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
