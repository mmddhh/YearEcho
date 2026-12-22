package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.client.render.geo.SimpleGeoModel;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;

public final class RocketChairRenderer extends GeoEntityRenderer<RocketChairEntity> {
	private static final ResourceLocation OAK = YearEcho.id("textures/entity/firework/rocket_chair_oak.png");
	private static final ResourceLocation BAMBOO = YearEcho.id("textures/entity/firework/rocket_chair_bamboo.png");

	public static ResourceLocation texture(boolean bamboo) {
		return bamboo ? BAMBOO : OAK;
	}

	public RocketChairRenderer(EntityRendererProvider.Context context) {
		super(context, new SimpleGeoModel<RocketChairEntity>("rocket_chair") {
			@Override
			public ResourceLocation getTextureResource(RocketChairEntity chair) {
				return RocketChairRenderer.texture(chair.bamboo());
			}
		});
		shadowRadius = 0.55F;
		addRenderLayer(new PyroGlowLayer<>(this));
	}

	public static Quaternionf rotation(RocketChairEntity chair, float partial) {
		return chair.attitude(partial);
	}

	@Override
	public void render(RocketChairEntity chair, float yaw, float partial, PoseStack poses, MultiBufferSource buffers, int light) {
		var client = Minecraft.getInstance();
		if (client.player != null && client.options.getCameraType().isFirstPerson() && client.getCameraEntity() == client.player
				&& chair.getFirstPassenger() == client.player) {
			return;
		}
		super.render(chair, yaw, partial, poses, buffers, light);
	}

	public static void pose(PoseStack poses, RocketChairEntity chair, float partial, double pivot) {
		poses.translate(0, pivot, 0);
		poses.mulPose(rotation(chair, partial).rotateY(Mth.PI));
		poses.translate(0, -pivot, 0);
	}

	@Override
	protected void applyRotations(RocketChairEntity chair, PoseStack poses, float age, float yaw, float partial, float scale) {
		pose(poses, chair, partial, RocketChairEntity.SEAT);
	}
}
