package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.client.render.geo.SimpleGeoModel;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public class FlyingBasinRenderer extends GeoEntityRenderer<FlyingBasinEntity> {
	public FlyingBasinRenderer(EntityRendererProvider.Context context) {
		super(context, new DynamicBasinModel());
		this.shadowRadius = 0.35F;
	}

	@Override
	protected void applyRotations(
			FlyingBasinEntity animatable,
			PoseStack poseStack,
			float ageInTicks,
			float rotationYaw,
			float partialTick,
			float nativeScale) {
		double pivotY = EntityContactBoxes.pivotY(animatable);
		poseStack.translate(0.0, pivotY, 0.0);
		poseStack.mulPose(EntityContactBoxes.rotation(animatable, partialTick));
		poseStack.translate(0.0, -pivotY, EntityContactBoxes.basinOffsetZ(animatable));
		float scale = EntityContactBoxes.basinScale(animatable);
		poseStack.scale(scale, scale, scale);
	}

	private static class DynamicBasinModel extends GeoModel<FlyingBasinEntity> {
		private static final ResourceLocation BASIN_MODEL = ModGeoResources.model("iron_basin");
		private static final ResourceLocation BASIN_TEXTURE = ModGeoResources.texture("iron_basin");
		private static final ResourceLocation BUCKET_MODEL = ModGeoResources.model("iron_bucket");
		private static final ResourceLocation BUCKET_TEXTURE = ModGeoResources.texture("iron_bucket");

		@Override
		public ResourceLocation getModelResource(FlyingBasinEntity animatable) {
			return animatable.isBucket() ? BUCKET_MODEL : BASIN_MODEL;
		}

		@Override
		public ResourceLocation getTextureResource(FlyingBasinEntity animatable) {
			return animatable.isBucket() ? BUCKET_TEXTURE : BASIN_TEXTURE;
		}

		@Override
		public ResourceLocation getAnimationResource(FlyingBasinEntity animatable) {
			return SimpleGeoModel.EMPTY_ANIMATION;
		}
	}
}
