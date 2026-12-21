package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public final class LighterModel {
	private static FixtureMesh body;
	private static FixtureMesh lid;
	private static Vector3f lidPivot;
	private static Vector3f grip;
	private static Vector3f flame;

	public static void reload(ResourceManager resources) {
		var geometry = FixtureMesh.geometry(resources, "lighter");
		body = new FixtureMesh(ModGeoResources.texture("lighter"));
		lid = new FixtureMesh(body.texture);
		body.bake(geometry, "body", 0);
		lid.bake(geometry, "lid", 0);
		lidPivot = FixtureMesh.pivot(geometry, "lid");
		grip = FixtureMesh.locator(geometry, "body", "grip");
		flame = FixtureMesh.locator(geometry, "body", "flame");
	}

	static void alignGrip(PoseStack poses, int side) {
		if (side > 0) {
			poses.mulPose(Axis.YP.rotationDegrees(180));
		}
		poses.translate(-grip.x, -grip.y, -grip.z);
	}

	static Vector3f render(PoseStack poses, MultiBufferSource buffers, int light, float lidDegrees) {
		body.draw(poses, buffers, light);
		poses.pushPose();
		poses.translate(lidPivot.x, lidPivot.y, lidPivot.z);
		poses.mulPose(Axis.ZP.rotationDegrees(lidDegrees));
		poses.translate(-lidPivot.x, -lidPivot.y, -lidPivot.z);
		lid.draw(poses, buffers, light);
		poses.popPose();
		return poses.last().pose().transformPosition(new Vector3f(flame));
	}
}
