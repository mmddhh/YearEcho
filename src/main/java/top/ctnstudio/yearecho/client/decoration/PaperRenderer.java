package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.ctnstudio.yearecho.common.decoration.Ink;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;
import top.ctnstudio.yearecho.world.blockentity.decoration.PaperEntity;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;
import top.ctnstudio.yearecho.common.decoration.PaperRun;
import top.ctnstudio.yearecho.common.decoration.PaperSurface;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.List;

public class PaperRenderer implements BlockEntityRenderer<PaperEntity> {
	private static String previewData = "";
	private static List<String> previewTiles = List.of();

	public static void open(PlayerInteractEvent.RightClickBlock event) {
		if (!event.getLevel().isClientSide() || !event.getItemStack().is(YearEchoItems.WRITING_BRUSH.get())
				|| !event.getEntity().mayBuild() || event.getEntity().isSpectator()) {
			return;
		}
		PaperRun run = PaperRun.find(event.getLevel(), event.getPos());
		if (run == null) {
			return;
		}
		event.setCancellationResult(InteractionResult.SUCCESS);
		event.setCanceled(true);
		Minecraft.getInstance().setScreen(new PaperScreen(event.getPos(), run));
	}

	public static void preview(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
			return;
		}
		InkTextures.nextFrame();
		Minecraft minecraft = Minecraft.getInstance();
		var player = minecraft.player;
		if (player == null || player.isSpectator() || minecraft.options.hideGui
				|| !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		InteractionHand hand = player.getMainHandItem().getItem() instanceof PaperItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		var stack = player.getItemInHand(hand);
		if (!(stack.getItem() instanceof PaperItem item)) {
			return;
		}
		String data = PaperItem.read(stack);
		if (data.isEmpty()) {
			return;
		}
		if (!data.equals(previewData)) {
			previewTiles = Ink.tiles(data);
			previewData = data;
		}
		var tiles = previewTiles;
		if (tiles.isEmpty()) {
			return;
		}
		var context = new BlockPlaceContext(player, hand, stack, hit);
		BlockState state = item.getBlock().getStateForPlacement(context);
		boolean valid = state != null && context.canPlace() && PaperItem.fits(context, state, tiles.size());
		if (state == null) {
			state = item.getBlock().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, player.getDirection().getOpposite());
		}
		Direction step = PaperBlock.along(state);
		BlockPos start = context.getClickedPos();
		Vec3 camera = event.getCamera().getPosition();
		PoseStack poses = event.getPoseStack();
		var buffers = minecraft.renderBuffers().bufferSource();
		for (int index = 0; index < tiles.size(); index++) {
			BlockPos pos = start.relative(step, index);
			BlockState part = PaperBlock.refresh(state, player.level(), pos);
			if (state.hasProperty(PaperBlock.PART)) {
				boolean before = index > 0 || PaperBlock.matches(state, player.level().getBlockState(pos.relative(step.getOpposite())));
				boolean after = index + 1 < tiles.size() || PaperBlock.matches(state, player.level().getBlockState(pos.relative(step)));
				part = part.setValue(PaperBlock.PART, PaperBlock.part(before, after));
			}
			poses.pushPose();
			poses.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
			draw(PaperSurface.resolve(player.level(), pos, part), tiles.get(index), poses, buffers, 0xF000F0, true, valid);
			poses.popPose();
		}
	}

	private static void draw(PaperSurface surface, String ink, PoseStack poses, MultiBufferSource buffers,
	                         int light, boolean preview, boolean valid) {
		poses.pushPose();
		poses.translate(surface.center.x, surface.center.y, surface.center.z);
		switch (surface.normal) {
			case NORTH -> poses.mulPose(Axis.YP.rotationDegrees(180));
			case WEST -> poses.mulPose(Axis.YP.rotationDegrees(-90));
			case EAST -> poses.mulPose(Axis.YP.rotationDegrees(90));
			case UP -> poses.mulPose(Axis.XP.rotationDegrees(-90));
			case DOWN -> poses.mulPose(Axis.XP.rotationDegrees(90));
			case SOUTH -> {
			}
		}
		if (surface.turn != 0) {
			poses.mulPose(Axis.ZP.rotationDegrees(-90 * surface.turn));
		}
		int color = preview ? valid ? 0x94FFFFFF : 0xBEFF3030 : 0xFFFFFFFF;
		if (surface.chest) {
			if (surface.state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
				poses.scale(0.1875F, 0.1875F, 1);
				poses.translate(0, 0.5, 0);
				BlockState upper = surface.state.cycle(BlockStateProperties.DOUBLE_BLOCK_HALF);
				layer(poses, buffers, InkTextures.paper(PaperSurface.texture(upper)), light, color, surface.flipped);
				poses.translate(0, -1, 0);
			} else {
				poses.scale(0.375F, 0.375F, 1);
			}
		}
		if (preview || surface.state.getValue(PaperBlock.SPECIAL)) {
			ResourceLocation paper = InkTextures.paper(PaperSurface.texture(surface.state));
			layer(poses, buffers, paper, light, color, surface.flipped);
		}
		if (!ink.isEmpty()) {
			var texture = InkTextures.ink(ink);
			poses.translate(0, 0, 0.0015);
			if (texture != null) {
				layer(poses, buffers, texture, light, color, false);
			}
		}
		poses.popPose();
	}

	private static void layer(PoseStack poses, MultiBufferSource buffers, ResourceLocation image, int light, int color, boolean flipped) {
		var pose = poses.last();
		var vertices = buffers.getBuffer(RenderType.entityTranslucent(image));
		vertex(pose, vertices, light, color, 0, 0, flipped);
		vertex(pose, vertices, light, color, 0, 1, flipped);
		vertex(pose, vertices, light, color, 1, 1, flipped);
		vertex(pose, vertices, light, color, 1, 0, flipped);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer vertices, int light, int color, float column, float row, boolean flipped) {
		vertices.addVertex(pose, column - 0.5F, 0.5F - row, 0).setColor(color).setUv(flipped ? 1 - column : column, row)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
	}

	@Override
	public void render(PaperEntity paper, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		if (paper.ink().isEmpty() && !paper.getBlockState().getValue(PaperBlock.SPECIAL)) {
			return;
		}
		draw(paper.surface(), paper.ink(), poses, buffers, light, false, true);
	}
}
