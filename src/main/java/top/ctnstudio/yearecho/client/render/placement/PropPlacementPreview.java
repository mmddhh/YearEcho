package top.ctnstudio.yearecho.client.render.placement;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public final class PropPlacementPreview {
	private static final int MAIN_AXIS_COLOR = 0xFF56E8FF;
	private static final int FORWARD_COLOR = 0xFFFFC85A;
	private static final int MODEL_ALPHA = 112;
	private static final int INVALID_MARKER_COLOR = 0xD0FF4848;
	private static final double INVALID_MARKER_RADIUS = 0.075;
	private static final double INVALID_MARKER_OFFSET = 0.018;
	@Nullable
	private static PhysicsPropEntity cachedPreview;
	@Nullable
	private static Player cachedPlayer;
	private static ItemStack cachedStack = ItemStack.EMPTY;

	public static void clear() {
		cachedPreview = null;
		cachedPlayer = null;
		cachedStack = ItemStack.EMPTY;
	}

	public static void render(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Player player = minecraft.player;
		if (player == null) {
			clear();
			return;
		}
		HitResult hit = minecraft.hitResult;
		if (hit == null || minecraft.options.hideGui || !canPreview(minecraft, player)) {
			return;
		}
		ItemStack stack = player.getMainHandItem();
		if (!PropPlacement.canPlace(player, stack)) {
			clear();
			return;
		}
		PhysicsPropEntity preview = cachedPreview;
		if (preview == null || cachedPlayer != player || preview.level() != player.level()
				|| !ItemStack.isSameItemSameComponents(cachedStack, stack)) {
			preview = PropPlacement.createPreview(player, stack);
			cachedPreview = preview;
			cachedPlayer = player;
			cachedStack = stack.copy();
		}
		float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
		Boolean valid = PropPlacement.updatePreview(player, stack, hit, preview, partialTick);
		if (valid == null) {
			return;
		}
		Vec3 offset = preview.position().subtract(event.getCamera().getPosition());
		PoseStack poses = event.getPoseStack();
		var buffers = minecraft.renderBuffers().bufferSource();
		var dispatcher = minecraft.getEntityRenderDispatcher();
		EntityRenderer<? super PhysicsPropEntity> renderer = dispatcher.getRenderer(preview);
		RenderType modelType = RenderType.entityNoOutline(renderer.getTextureLocation(preview));

		poses.pushPose();
		try {
			poses.translate(offset.x, offset.y, offset.z);
			poses.pushPose();
			try {
				Vec3 renderOffset = renderer.getRenderOffset(preview, partialTick);
				poses.translate(renderOffset.x, renderOffset.y, renderOffset.z);
				renderer.render(preview, preview.getYRot(), partialTick, poses,
						renderType -> new PreviewVertices(buffers.getBuffer(modelType), valid),
						dispatcher.getPackedLightCoords(preview, partialTick));
			} finally {
				poses.popPose();
			}
			double pivot = EntityContactBoxes.pivotY(preview);
			poses.translate(0.0, pivot, 0.0);
			poses.mulPose(EntityContactBoxes.rotation(preview, partialTick));
			poses.translate(0.0, -pivot, 0.0);
			renderAxes(poses.last(), buffers.getBuffer(RenderType.lines()));
		} finally {
			poses.popPose();
		}
		if (!valid) {
			renderInvalidMarker(event, hit, buffers.getBuffer(RenderType.lines()));
		}
	}

	private static void renderInvalidMarker(RenderLevelStageEvent event, HitResult hit, VertexConsumer vertices) {
		Vec3 relativeHit = hit.getLocation().subtract(event.getCamera().getPosition());
		Vec3 markerPosition = relativeHit.subtract(relativeHit.normalize().scale(INVALID_MARKER_OFFSET));
		PoseStack poses = event.getPoseStack();
		poses.pushPose();
		try {
			poses.translate(markerPosition.x, markerPosition.y, markerPosition.z);
			poses.mulPose(event.getCamera().rotation());
			double radius = INVALID_MARKER_RADIUS;
			line(poses.last(), vertices, new Vec3(-radius, -radius, 0.0), new Vec3(radius, radius, 0.0),
					INVALID_MARKER_COLOR);
			line(poses.last(), vertices, new Vec3(-radius, radius, 0.0), new Vec3(radius, -radius, 0.0),
					INVALID_MARKER_COLOR);
		} finally {
			poses.popPose();
		}
	}

	private static boolean canPreview(Minecraft minecraft, Player player) {
		return minecraft.screen == null && !player.isSpectator() && !player.isUsingItem();
	}

	private static void renderAxes(PoseStack.Pose pose, VertexConsumer vertices) {
		Vec3 axisBase = new Vec3(0.0, 0.25, 0.0);
		Vec3 axisTip = new Vec3(0.0, 1.0, 0.0);
		line(pose, vertices, axisBase, axisTip, MAIN_AXIS_COLOR);
		line(pose, vertices, axisTip, new Vec3(-0.12, 0.80, 0.0), MAIN_AXIS_COLOR);
		line(pose, vertices, axisTip, new Vec3(0.12, 0.80, 0.0), MAIN_AXIS_COLOR);
		line(pose, vertices, axisTip, new Vec3(0.0, 0.80, -0.12), MAIN_AXIS_COLOR);
		line(pose, vertices, axisTip, new Vec3(0.0, 0.80, 0.12), MAIN_AXIS_COLOR);

		Vec3 forwardBase = new Vec3(0.0, 0.65, 0.0);
		Vec3 forwardTip = new Vec3(0.0, 0.65, 0.45);
		line(pose, vertices, forwardBase, forwardTip, FORWARD_COLOR);
		line(pose, vertices, forwardTip, new Vec3(-0.09, 0.65, 0.31), FORWARD_COLOR);
		line(pose, vertices, forwardTip, new Vec3(0.09, 0.65, 0.31), FORWARD_COLOR);
	}

	private static void line(PoseStack.Pose pose, VertexConsumer vertices, Vec3 start, Vec3 end, int color) {
		Vec3 direction = end.subtract(start).normalize();
		vertices.addVertex(pose, (float) start.x, (float) start.y, (float) start.z)
				.setColor(color)
				.setNormal(pose, (float) direction.x, (float) direction.y, (float) direction.z);
		vertices.addVertex(pose, (float) end.x, (float) end.y, (float) end.z)
				.setColor(color)
				.setNormal(pose, (float) direction.x, (float) direction.y, (float) direction.z);
	}

	private record PreviewVertices(VertexConsumer delegate, boolean valid) implements VertexConsumer {

		@Override
		public @NotNull VertexConsumer addVertex(float x, float y, float z) {
			delegate.addVertex(x, y, z);
			return this;
		}

		@Override
		public @NotNull VertexConsumer setColor(int red, int green, int blue, int alpha) {
			if (valid) {
				delegate.setColor(red, green, blue, alpha * MODEL_ALPHA / 255);
			} else {
				delegate.setColor(255, green / 5, blue / 5, alpha * MODEL_ALPHA / 255);
			}
			return this;
		}

		@Override
		public @NotNull VertexConsumer setUv(float u, float v) {
			delegate.setUv(u, v);
			return this;
		}

		@Override
		public @NotNull VertexConsumer setUv1(int u, int v) {
			delegate.setUv1(u, v);
			return this;
		}

		@Override
		public @NotNull VertexConsumer setUv2(int u, int v) {
			delegate.setUv2(u, v);
			return this;
		}

		@Override
		public @NotNull VertexConsumer setNormal(float x, float y, float z) {
			delegate.setNormal(x, y, z);
			return this;
		}
	}
}
