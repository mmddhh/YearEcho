package top.ctnstudio.yearecho.client.render.trajectory;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerAdhesion;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerTrajectoryUtil;

import java.util.ArrayList;
import java.util.List;

public class FirecrackerTrajectoryPreview {
	private static final int PREVIEW_TICKS = 80;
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
	private static final ResourceLocation WHITE_TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

	public static void render(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Player player = minecraft.player;
		if (player == null || minecraft.screen != null || !player.isUsingItem()
				|| !FirecrackerItem.isThrowable(player.getUseItem())) {
			return;
		}
		Level level = player.level();
		FuseState fuse = player.getUseItem().get(YearEchoDataComponents.FUSE.get());
		boolean lit = fuse != null;
		int maxSteps = PREVIEW_TICKS;
		boolean fuseLimited = false;
		if (lit) {
			int remainingTicks = fuse.remaining(level.getGameTime());
			if (remainingTicks <= 0) {
				return;
			}
			fuseLimited = remainingTicks <= PREVIEW_TICKS;
			maxSteps = Math.min(PREVIEW_TICKS, remainingTicks);
		}
		float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
		float chargeTicks = player.getTicksUsingItem() + partialTick;
		Vec3 start = player.getEyePosition(partialTick).add(0.0, -0.1, 0.0);
		Vec3 movement = player.getKnownMovement();
		Vec3 velocity = player.getViewVector(partialTick)
				.scale(FirecrackerTrajectoryUtil.throwSpeed(chargeTicks))
				.add(movement.x, player.onGround() ? 0.0 : movement.y, movement.z);

		Trajectory trajectory = simulate(level, player, start, velocity, maxSteps, fuseLimited);
		if (trajectory.points.size() < 2) {
			return;
		}
		Vec3 camera = event.getCamera().getPosition();
		var buffers = minecraft.renderBuffers().bufferSource();
		RenderType renderType = RenderType.entityTranslucent(WHITE_TEXTURE, false);
		VertexConsumer vertices = buffers.getBuffer(renderType);
		PoseStack.Pose pose = event.getPoseStack().last();

		int red = 255;
		int green = lit ? 112 : 242;
		int blue = lit ? 52 : 198;

		renderRibbon(vertices, pose, camera, trajectory.points, red, green, blue);
		if (trajectory.landingPoint != null && trajectory.landingNormal != null) {
			renderSurfaceRing(vertices, pose, camera, trajectory.landingPoint, trajectory.landingNormal,
					red, green, blue);
		} else {
			if (trajectory.airburst) {
				Vec3 endPoint = trajectory.points.getLast();
				renderAirburstMarker(vertices, pose, camera, endPoint, red, green, blue);
			}
		}
		buffers.endBatch(renderType);
	}

	private static Trajectory simulate(
			Level level,
			Player player,
			Vec3 start,
			Vec3 initialVelocity,
			int maxSteps,
			boolean fuseLimited) {
		List<Vec3> points = new ArrayList<>(maxSteps + 1);
		points.add(start);

		Vec3 position = start;
		Vec3 velocity = initialVelocity;
		Vec3 landingPoint = null;
		Vec3 landingNormal = null;
		int bounces = 0;

		for (int tick = 0; tick < maxSteps; tick++) {
			Vec3 next = position.add(velocity);
			BlockHitResult hit = level.clip(new ClipContext(position, next, ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, player));
			if (hit.getType() == HitResult.Type.BLOCK) {
				Vec3 contact = hit.getLocation();
				Direction face = hit.getDirection();
				points.add(contact);
				Vec3 bounced = FirecrackerTrajectoryUtil.bounceVelocity(velocity, face);
				bounces++;
				if (FirecrackerAdhesion.isSticky(player.getUseItem()) || FirecrackerTrajectoryUtil.shouldSettle(face, bounced, bounces)) {
					landingPoint = contact;
					landingNormal = Vec3.atLowerCornerOf(face.getNormal());
					break;
				}
				position = FirecrackerTrajectoryUtil.offsetContact(contact, face);
				velocity = FirecrackerTrajectoryUtil.continuedVelocity(face, bounced, bounces);
			} else {
				position = next;
				points.add(position);
			}
			boolean inWater = level.getFluidState(BlockPos.containing(position)).is(FluidTags.WATER);
			velocity = velocity.scale(inWater ? 0.8 : 0.99).add(0.0, -0.03, 0.0);
		}
		boolean airburst = fuseLimited && landingPoint == null;
		return new Trajectory(points, landingPoint, landingNormal, airburst);
	}

	private static void renderRibbon(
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

	private static void renderSurfaceRing(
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

	private static void renderAirburstMarker(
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

	private static void renderRing(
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
		emitVertex(vertices, pose, corner0, startNormal, red, green, blue, startAlpha, 0.0F, 0.0F);
		emitVertex(vertices, pose, corner1, startNormal, red, green, blue, startAlpha, 0.0F, 1.0F);
		emitVertex(vertices, pose, corner2, endNormal, red, green, blue, endAlpha, 1.0F, 1.0F);
		emitVertex(vertices, pose, corner3, endNormal, red, green, blue, endAlpha, 1.0F, 0.0F);
	}

	private static void emitVertex(
			VertexConsumer vertices,
			PoseStack.Pose pose,
			Vec3 point,
			Vec3 normal,
			int red, int green, int blue, int alpha,
			float u, float v) {
		vertices.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
				.setColor(red, green, blue, alpha)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightTexture.FULL_BRIGHT)
				.setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
	}

	private record Trajectory(
			List<Vec3> points,
			@Nullable Vec3 landingPoint,
			@Nullable Vec3 landingNormal,
			boolean airburst) {
	}
}
