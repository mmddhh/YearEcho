package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import top.ctnstudio.yearecho.client.decoration.SparklerModel;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public final class FirecrackerChainRenderer extends EntityRenderer<FirecrackerChainEntity> {
	public FirecrackerChainRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.22F;
	}

	@Override
	public void render(FirecrackerChainEntity entity, float yaw, float partialTick, PoseStack poses,
	                   MultiBufferSource buffers, int light) {
		double pivot = EntityContactBoxes.pivotY(entity);
		poses.pushPose();
		poses.translate(0, pivot, 0);
		poses.mulPose(EntityContactBoxes.rotation(entity, partialTick));
		poses.translate(0, entity.modelHeight() - pivot, 0);
		SparklerModel.renderChain(entity, poses, buffers, light);
		poses.popPose();
		super.render(entity, yaw, partialTick, poses, buffers, light);
	}

	@Override
	public ResourceLocation getTextureLocation(FirecrackerChainEntity entity) {
		return ModGeoResources.texture("firecracker_chain");
	}
}
