package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public final class PhysicsItemRenderer extends EntityRenderer<ItemEntity> {
	private final ItemRenderer itemRenderer;
	private final ItemEntityRenderer vanillaRenderer;

	public PhysicsItemRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.itemRenderer = context.getItemRenderer();
		this.vanillaRenderer = new ItemEntityRenderer(context);
		this.shadowRadius = 0.15F;
		this.shadowStrength = 0.75F;
	}

	@Override
	public void render(
			ItemEntity entity,
			float entityYaw,
			float partialTick,
			@NotNull PoseStack poseStack,
			@NotNull MultiBufferSource buffer,
			int packedLight) {
		ItemStack stack = entity.getItem();
		if (stack.isEmpty()) {
			return;
		}
		// 拾取粒子复制物品时保留注册类型，但副本是原版 ItemEntity。
		if (!(entity instanceof PhysicsItemEntity physicsItem)) {
			vanillaRenderer.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
			return;
		}
		poseStack.pushPose();
		double pivotY = EntityContactBoxes.pivotY(physicsItem);
		poseStack.translate(0.0, pivotY, 0.0);
		poseStack.mulPose(EntityContactBoxes.rotation(physicsItem, partialTick));
		poseStack.scale(1.15F, 1.15F, 1.15F);
		itemRenderer.renderStatic(stack, ItemDisplayContext.GROUND, packedLight, OverlayTexture.NO_OVERLAY,
				poseStack, buffer, entity.level(), entity.getId());
		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
	}

	@Override
	public @NotNull ResourceLocation getTextureLocation(@NotNull ItemEntity entity) {
		return InventoryMenu.BLOCK_ATLAS;
	}
}
