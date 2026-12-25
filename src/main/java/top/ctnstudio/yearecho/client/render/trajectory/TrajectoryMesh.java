package top.ctnstudio.yearecho.client.render.trajectory;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.util.List;

class TrajectoryMesh {
	private static final double RIBBON_HALF_WIDTH = 0.036;
	private static final float FADE_IN_SEGMENTS = 4.0F;
	private static final int RIBBON_ALPHA = 158;
	private static final int LANDING_RING_SEGMENTS = 20;
	private static final double LANDING_RING_INNER = 0.18;
	private static final double LANDING_RING_OUTER = 0.25;
	private static final double LANDING_RING_OFFSET = 0.02;
	private static final int LANDING_RING_ALPHA = 185;
	private static final int AIRBURST_RING_SEGMENTS = 16;
	private static final double AIRBURST_RING_INNER = 0.14;
	private static final double AIRBURST_RING_OUTER = 0.20;
	private static final double AIRBURST_CORE_HALF_SIZE = 0.055;
	private static final int AIRBURST_RING_ALPHA = 195;
	private static final int AIRBURST_CORE_ALPHA = 220;

	static void renderRibbon(
			VertexConsumer vertices,
			PoseStack.Pose pose,
			Vec3 camera,
			List<Vec3> points,
			int red, int green, int blue) {
		int count = points.size();
		Vec3 previousLeft = Vec3.ZERO;
		Vec3 previousRight = Vec3.ZERO;
		Vec3 previousNormal = Vec3.ZERO;
		int previousAlpha = 0;

		for (int index = 0; index < count; index++) {
			Vec3 current = points.get(index);
			Vec3 before = points.get(Math.max(0, index - 1));
			Vec3 after = points.get(Math.min(index + 1, count - 1));
			Vec3 tangent = after.subtract(before);

			Vec3 toCamera = camera.subtract(current);
			Vec3 viewNormal = toCamera.lengthSqr() > 1.0E-8 ? toCamera.normalize() : new Vec3(0.0, 1.0, 0.0);
			Vec3 side = tangent.cross(viewNormal);
			if (side.lengthSqr() < 1.0E-8) {
				side = tangent.cross(new Vec3(0.0, 1.0, 0.0));
			}
			if (side.lengthSqr() < 1.0E-8) {
				side = new Vec3(1.0, 0.0, 0.0);
			}
			Vec3 offset = side.normalize().scale(RIBBON_HALF_WIDTH);
			Vec3 relative = current.subtract(camera);
			Vec3 left = relative.add(offset);
			Vec3 right = relative.subtract(offset);
			float fadeIn = Mth.clamp(index / FADE_IN_SEGMENTS, 0.0F, 1.0F);
			int alpha = Math.round(RIBBON_ALPHA * fadeIn);
			if (index > 0) {
				emitQuad(vertices, pose, previousLeft, previousRight, right, left,
						previousNormal, viewNormal, red, green, blue, previousAlpha, alpha);
			}
			previousLeft = left;
			previousRight = right;
			previousNormal = viewNormal;
			previousAlpha = alpha;
		}
	}

	static void renderSurfaceRing(
			VertexConsumer vertices,
			PoseStack.Pose pose,
			Vec3 camera,
			Vec3 point,
			Vec3 normal,
			int red, int green, int blue) {
		Vec3 unitNormal = normal.normalize();
		Vec3 reference = Math.abs(unitNormal.y) > 0.99 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 axisU = reference.cross(unitNormal).normalize();
		Vec3 axisV = unitNormal.cross(axisU).normalize();
		Vec3 center = point.add(unitNormal.scale(LANDING_RING_OFFSET)).subtract(camera);

		renderRing(vertices, pose, center, axisU, axisV, unitNormal,
				LANDING_RING_INNER, LANDING_RING_OUTER, LANDING_RING_SEGMENTS,
				red, green, blue, LANDING_RING_ALPHA);
	}

	static void renderAirburstMarker(
			VertexConsumer vertices,
			PoseStack.Pose pose,
			Vec3 camera,
			Vec3 point,
			int red, int green, int blue) {
		Vec3 toCamera = camera.subtract(point);
		Vec3 viewNormal = toCamera.lengthSqr() > 1.0E-8 ? toCamera.normalize() : new Vec3(0.0, 1.0, 0.0);
		Vec3 reference = Math.abs(viewNormal.y) > 0.99 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = reference.cross(viewNormal).normalize();
		Vec3 up = viewNormal.cross(right).normalize();
		Vec3 center = point.subtract(camera);

		renderRing(vertices, pose, center, right, up, viewNormal,
				AIRBURST_RING_INNER, AIRBURST_RING_OUTER, AIRBURST_RING_SEGMENTS,
				red, green, blue, AIRBURST_RING_ALPHA);

		Vec3 halfRight = right.scale(AIRBURST_CORE_HALF_SIZE);
		Vec3 halfUp = up.scale(AIRBURST_CORE_HALF_SIZE);
		emitQuad(vertices, pose,
				center.subtract(halfRight).subtract(halfUp),
				center.add(halfRight).subtract(halfUp),
				center.add(halfRight).add(halfUp),
				center.subtract(halfRight).add(halfUp),
				viewNormal, viewNormal,
				255, 224, 156, AIRBURST_CORE_ALPHA, AIRBURST_CORE_ALPHA);
	}

	static void renderRing(
			VertexConsumer vertices,
			PoseStack.Pose pose,
			Vec3 center,
			Vec3 axisU, Vec3 axisV,
			Vec3 normal,
			double innerRadius, double outerRadius,
			int segments,
			int red, int green, int blue, int alpha) {
		for (int index = 0; index < segments; index++) {
			double angle0 = (Math.PI * 2.0 * index) / segments;
			double angle1 = (Math.PI * 2.0 * (index + 1)) / segments;
			Vec3 radial0 = axisU.scale(Math.cos(angle0)).add(axisV.scale(Math.sin(angle0)));
			Vec3 radial1 = axisU.scale(Math.cos(angle1)).add(axisV.scale(Math.sin(angle1)));

			emitQuad(vertices, pose,
					center.add(radial0.scale(innerRadius)),
					center.add(radial0.scale(outerRadius)),
					center.add(radial1.scale(outerRadius)),
					center.add(radial1.scale(innerRadius)),
					normal, normal,
					red, green, blue, alpha, alpha);
		}
	}

	private static void emitQuad(
			VertexConsumer vertices,
			PoseStack.Pose pose,
			Vec3 corner0, Vec3 corner1, Vec3 corner2, Vec3 corner3,
			Vec3 startNormal, Vec3 endNormal,
			int red, int green, int blue,
			int startAlpha, int endAlpha) {
		FirecrackerTrajectoryPreview.emitVertex(vertices, pose, corner0, startNormal, red, green, blue, startAlpha, 0.0F, 0.0F);
		FirecrackerTrajectoryPreview.emitVertex(vertices, pose, corner1, startNormal, red, green, blue, startAlpha, 0.0F, 1.0F);
		FirecrackerTrajectoryPreview.emitVertex(vertices, pose, corner2, endNormal, red, green, blue, endAlpha, 1.0F, 1.0F);
		FirecrackerTrajectoryPreview.emitVertex(vertices, pose, corner3, endNormal, red, green, blue, endAlpha, 1.0F, 0.0F);
	}
}
