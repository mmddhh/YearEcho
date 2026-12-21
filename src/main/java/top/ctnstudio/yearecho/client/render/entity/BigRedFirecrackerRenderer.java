package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public final class BigRedFirecrackerRenderer extends EntityRenderer<BigRedFirecracker> {
	private final BlockRenderDispatcher blocks;
	public static final ModelResourceLocation SECTION = ModelResourceLocation.standalone(
			YearEcho.id("block/firecracker/big_red_firecracker_hanging_1"));

	public BigRedFirecrackerRenderer(EntityRendererProvider.Context context) {
		super(context);
		blocks = context.getBlockRenderDispatcher();
		shadowRadius = .12F;
	}

	@Override
	public void render(BigRedFirecracker entity, float yaw, float partialTick, PoseStack poses,
	                   MultiBufferSource buffers, int light) {
		poses.pushPose();
		double pivot = EntityContactBoxes.pivotY(entity);
		poses.translate(0, pivot, 0);
		poses.mulPose(EntityContactBoxes.rotation(entity, partialTick));
		// 悬挂单节在 16 单位模型中占据 Y 轴 12～16 的区间，将其中点对齐绳索枢轴。
		poses.scale(1, BigRedFirecracker.HEIGHT * 4, 1);
		poses.translate(-0.5, -14.0 / 16, -0.5);
		int localLight = LevelRenderer.getLightColor(entity.level(), BlockPos.containing(entity.position()));
		var model = Minecraft.getInstance().getModelManager().getModel(SECTION);
		blocks.getModelRenderer().renderModel(poses.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
				model, 1, 1, 1, localLight, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
		poses.popPose();
	}

	@Override
	public @NotNull ResourceLocation getTextureLocation(@NotNull BigRedFirecracker entity) {
		return InventoryMenu.BLOCK_ATLAS;
	}
}
