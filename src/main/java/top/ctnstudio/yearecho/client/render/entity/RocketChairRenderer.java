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

public final class RocketChairRenderer extends GeoEntityRenderer<RocketChairEntity> {
	private static final ResourceLocation OAK = YearEcho.id("textures/entity/firework/rocket_chair_oak.png");
	private static final ResourceLocation BAMBOO = YearEcho.id("textures/entity/firework/rocket_chair_bamboo.png");

	public RocketChairRenderer(EntityRendererProvider.Context context) {
		super(context, new SimpleGeoModel<RocketChairEntity>("rocket_chair") {
			@Override
			public ResourceLocation getTextureResource(RocketChairEntity chair) {
				return chair.bamboo() ? BAMBOO : OAK;
			}
		});
		shadowRadius = 0.55F;
		addRenderLayer(new PyroGlowLayer<>(this));
	}

	public static Quaternionf rotation(RocketChairEntity chair, float partial) {
		float yaw = Mth.rotLerp(partial, chair.yRotO, chair.getYRot());
		float vibration = chair.mode() == RocketChairEntity.CHARGE ? 1.8F : chair.heat() > 50 ? 0.5F : 0;
		float bank = chair.bank(partial) + vibration * Mth.sin((chair.tickCount + partial) * 2.5F);
		return new Quaternionf().rotationYXZ(-yaw * Mth.DEG_TO_RAD, chair.tilt(partial) * Mth.DEG_TO_RAD, bank * Mth.DEG_TO_RAD);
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
