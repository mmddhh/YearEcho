package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import top.ctnstudio.yearecho.world.block.decoration.ClusterLantern;
import top.ctnstudio.yearecho.world.block.decoration.FestivalFixture;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

import java.util.List;

public class FixtureRenderer implements BlockEntityRenderer<FestivalFixture.Display> {
	private static FixtureMesh lantern;
	private static FixtureMesh redLantern;
	private final FixtureMesh burner = new FixtureMesh("incense_burner");
	private final FixtureMesh ash = new FixtureMesh("sanzhuxiang");
	private final FixtureMesh stick = new FixtureMesh("incense");
	private final FixtureMesh litStick = new FixtureMesh("incense_lit");
	private final FixtureMesh[] litSticks = new FixtureMesh[3];
	private final FixtureMesh[] sticks = new FixtureMesh[3];

	public FixtureRenderer() {
		var resources = Minecraft.getInstance().getResourceManager();
		lantern = new FixtureMesh("festival_lantern");
		redLantern = new FixtureMesh("lantern_round");
		lantern.bake(FixtureMesh.geometry(resources, "festival_lantern"), "bb_main", 0);
		redLantern.bake(FixtureMesh.geometry(resources, "red_lantern"), "bb_main", 0);
		var model = FixtureMesh.geometry(resources, "incense_burner");
		for (String group : List.of("jiao", "shen", "shen1", "top", "wo")) {
			burner.bake(model, group, 0);
		}
		ash.bake(model, "xiang", 0);
		var single = FixtureMesh.geometry(resources, "held_incense");
		stick.bake(single, "stick", 6.5F);
		litStick.bake(single, "stick", 6.5F);
		for (int index = 0; index < sticks.length; index++) {
			sticks[index] = new FixtureMesh("sanzhuxiang");
			sticks[index].bake(model, "xiang" + index, 0);
			litSticks[index] = new FixtureMesh("sanzhuxiang_lit");
			litSticks[index].bake(model, "xiang" + index, 0);
		}
	}

	public static void preview(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		var player = minecraft.player;
		if (player == null || player.isSpectator() || minecraft.options.hideGui
				|| !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		var hand = player.getMainHandItem().getItem() instanceof ClusterLantern.Placement
				? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		var stack = player.getItemInHand(hand);
		if (!(stack.getItem() instanceof ClusterLantern.Placement item)) {
			return;
		}
		var context = new BlockPlaceContext(player, hand, stack, hit);
		var state = item.getBlock().getStateForPlacement(context);
		int color = state == null ? 0xACFF3030 : 0x90FFFFFF;
		if (state == null) {
			state = item.getBlock().defaultBlockState()
					.setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
		}
		var pos = context.getClickedPos();
		var camera = event.getCamera().getPosition();
		var poses = event.getPoseStack();
		poses.pushPose();
		poses.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
		drawLantern(state, 0, poses, minecraft.renderBuffers().bufferSource(), 0xF000F0, color);
		poses.popPose();
	}

	private static void drawLantern(BlockState state, float sway, PoseStack poses, MultiBufferSource buffers, int light, int color) {
		int size = state.getBlock() instanceof ClusterLantern cluster ? cluster.size : 1;
		double center = size == 2 ? 1.0 : 0.5;
		poses.translate(center, 1, center);
		rotate(poses, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
		poses.mulPose(Axis.ZP.rotationDegrees(sway));
		poses.scale(size, size, size);
		poses.translate(0, -1, 0);
		boolean round = state.is(YearEchoBlocks.RED_LANTERN.get()) || state.is(YearEchoBlocks.MEDIUM_RED_LANTERN.get())
				|| state.is(YearEchoBlocks.LARGE_RED_LANTERN.get());
		(round ? redLantern : lantern).draw(poses, buffers, state.getValue(FestivalFixture.LIT) ? 0xF000F0 : light, color);
	}

	private static float angle(FestivalFixture.Display display, float partialTick) {
		if (display.getLevel() == null || !display.getBlockState().hasProperty(FestivalFixture.POWERED)) {
			return 0;
		}
		double time = display.getLevel().getGameTime() + partialTick + (display.getBlockPos().asLong() & 255);
		return (float) (Math.sin(time * 0.065) * 4 + Math.sin(time * 0.031) * 1.5);
	}

	private static void rotate(PoseStack poses, Direction face) {
		poses.mulPose(Axis.YP.rotationDegrees(switch (face) {
			case NORTH -> 180;
			case EAST -> 90;
			case WEST -> -90;
			default -> 0;
		}));
	}

	@Override
	public void render(FestivalFixture.Display display, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		draw(display.getBlockState(), angle(display, partialTick), poses, buffers, light);
	}

	@Override
	public AABB getRenderBoundingBox(FestivalFixture.Display display) {
		return display.bounds();
	}

	private void draw(BlockState state, float sway, PoseStack poses, MultiBufferSource buffers, int light) {
		poses.pushPose();
		if (state.hasProperty(FestivalFixture.POWERED)) {
			drawLantern(state, sway, poses, buffers, light, -1);
			poses.popPose();
			return;
		}
		poses.translate(0.5, 0, 0.5);
		if (state.getBlock() instanceof FestivalFixture.Burner) {
			rotate(poses, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
			burner.draw(poses, buffers, light);
			ash.draw(poses, buffers, light);
			var visibleSticks = state.getValue(FestivalFixture.LIT) ? litSticks : sticks;
			for (int index = 0; index < state.getValue(FestivalFixture.COUNT); index++) {
				visibleSticks[index].draw(poses, buffers, light);
			}
		} else {
			Direction face = state.getValue(BlockStateProperties.FACING);
			if (face != Direction.UP) {
				rotate(poses, face);
				poses.translate(0, 0.15, -0.46 - FestivalFixture.Stick.WALL_INSET);
				poses.mulPose(Axis.XP.rotationDegrees(24));
			}
			(state.getValue(FestivalFixture.LIT) ? litStick : stick).draw(poses, buffers, light);
		}
		poses.popPose();
	}
}
