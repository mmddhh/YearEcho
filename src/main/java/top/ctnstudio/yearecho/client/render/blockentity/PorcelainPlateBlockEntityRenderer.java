package top.ctnstudio.yearecho.client.render.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import top.ctnstudio.yearecho.common.blockentity.festival.PorcelainPlateBlockEntity;

public final class PorcelainPlateBlockEntityRenderer implements BlockEntityRenderer<PorcelainPlateBlockEntity> {
	private final ItemRenderer itemRenderer;

	public PorcelainPlateBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		itemRenderer = context.getItemRenderer();
	}

	@Override
	public void render(PorcelainPlateBlockEntity plate, float partialTick, PoseStack poses, MultiBufferSource buffers,
	                   int light, int overlay) {
		var stack = plate.getDisplayedItem();
		if (stack.isEmpty()) {
			return;
		}
		var level = plate.getLevel();
		boolean solid = itemRenderer.getModel(stack, level, null, 0).isGui3d();
		poses.pushPose();
		poses.translate(0.5, (solid ? 2.2 : 1.05) / 16, 0.5);
		poses.mulPose(Axis.YP.rotationDegrees(180 - plate.getItemYaw()));
		if (!solid) {
			poses.mulPose(Axis.XP.rotationDegrees(90));
		}
		float scale = solid ? 0.45F : 0.55F;
		poses.scale(scale, scale, scale);
		itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poses, buffers,
				level, (int) plate.getBlockPos().asLong());
		poses.popPose();
	}
}
