package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.client.render.geo.SimpleGeoModel;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public class ThrownFirecrackerRenderer extends GeoEntityRenderer<ThrownFirecracker> {
	private static final ResourceLocation MATCH_TEXTURE = ModGeoResources.texture("firecracker_match");

	public ThrownFirecrackerRenderer(EntityRendererProvider.Context context) {
		this(context, false);
	}

	public ThrownFirecrackerRenderer(EntityRendererProvider.Context context, boolean large) {
		super(context, new ThrownFirecrackerGeoModel(large));
		this.shadowRadius = 0.15F;
		addRenderLayer(new PyroGlowLayer<>(this));
	}

	@SuppressWarnings("UnstableApiUsage")
	@Override
	public void render(
			ThrownFirecracker entity,
			float entityYaw,
			float partialTick,
			@NotNull PoseStack poseStack,
			@NotNull MultiBufferSource bufferSource,
			int packedLight) {
		Vec3 center = entity.getBoundingBox().getCenter();
		int raised = LevelRenderer.getLightColor(entity.level(),
				BlockPos.containing(center.x, Math.max(center.y, entity.getY()) + 0.18, center.z));
		int blockLight = Math.max(LightTexture.block(packedLight), LightTexture.block(raised));
		int skyLight = Math.max(LightTexture.sky(packedLight), LightTexture.sky(raised));
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.pack(blockLight, skyLight));
	}

	@Override
	protected void applyRotations(
			ThrownFirecracker animatable,
			PoseStack poseStack,
			float ageInTicks,
			float rotationYaw,
			float partialTick,
			float nativeScale) {
		double pivotY = EntityContactBoxes.pivotY(animatable);
		poseStack.translate(0.0, pivotY, 0.0);
		poseStack.mulPose(EntityContactBoxes.rotation(animatable, partialTick));
		poseStack.translate(0.0, -pivotY, 0.0);
	}

	private static final class ThrownFirecrackerGeoModel extends SimpleGeoModel<ThrownFirecracker> {
		private ThrownFirecrackerGeoModel(boolean large) {
			super(large ? "firecracker_large" : "firecracker_normal");
		}

		@Override
		public void setCustomAnimations(ThrownFirecracker entity, long instanceId, AnimationState<ThrownFirecracker> state) {
			var fuse = getBone("fuse").orElseThrow();
			fuse.setHidden(entity.shouldHideFuse());
			fuse.setScaleY(entity.fuseRemainingRatio(state.getPartialTick()));
		}

		@Override
		public ResourceLocation getTextureResource(ThrownFirecracker animatable) {
			return animatable.isMatchCracker() ? MATCH_TEXTURE : super.getTextureResource(animatable);
		}
	}
}
