package top.ctnstudio.yearecho.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;

public final class GranularRenderer {
	public static void grain(BlockState material, PoseStack poses, MultiBufferSource buffer, int light, float size) {
		var sprite = Minecraft.getInstance().getBlockRenderer().getBlockModel(material).getParticleIcon();
		var vertices = new PileVertices(poses.last(), buffer.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS)), sprite, light);
		PileUv.box(vertices, -size / 2, -size / 2, -size / 2, size, size, size);
	}
}
