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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerAdhesion;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerTrajectoryUtil;

import java.util.ArrayList;
import java.util.List;

public class FirecrackerTrajectoryPreview {
	private static final int PREVIEW_TICKS = 80;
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

		TrajectoryMesh.renderRibbon(vertices, pose, camera, trajectory.points, red, green, blue);
		if (trajectory.landingPoint != null && trajectory.landingNormal != null) {
			TrajectoryMesh.renderSurfaceRing(vertices, pose, camera, trajectory.landingPoint, trajectory.landingNormal,
					red, green, blue);
		} else {
			if (trajectory.airburst) {
				Vec3 endPoint = trajectory.points.getLast();
				TrajectoryMesh.renderAirburstMarker(vertices, pose, camera, endPoint, red, green, blue);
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

	static void emitVertex(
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
