package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import top.ctnstudio.yearecho.client.decoration.BigRedModel;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public final class BigRedFirecrackerRenderer extends EntityRenderer<BigRedFirecracker> {
	public BigRedFirecrackerRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public void render(BigRedFirecracker entity, float yaw, float partialTick, PoseStack poses,
					   MultiBufferSource buffers, int light) {
		BigRedModel.render(entity, partialTick, poses, buffers);
		super.render(entity, yaw, partialTick, poses, buffers, light);
	}

	@Override
	public ResourceLocation getTextureLocation(BigRedFirecracker entity) {
		return ModGeoResources.texture("firecracker_normal");
	}
}
