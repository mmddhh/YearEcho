package top.ctnstudio.yearecho.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import top.ctnstudio.yearecho.client.decoration.HeldEffects;
import top.ctnstudio.yearecho.client.decoration.SparklerHand;
import top.ctnstudio.yearecho.network.clientbound.HeldTubeLaunchPayload;

/**
 * 手持物品共用渲染流程的公开入口。
 */
public final class HeldItemRenderApi {
	private HeldItemRenderApi() {
	}

	public static void animateArm(ModelPart arm, ItemStack stack, boolean left, float time, float pitch) {
		HeldEffects.pose(arm, stack, left, time, pitch);
	}

	public static boolean renderThirdPerson(Player player, ItemStack stack, HumanoidArm arm,
	                                        PoseStack poses, MultiBufferSource buffers, int light) {
		return HeldEffects.thirdPerson(player, stack, arm, poses, buffers, light);
	}

	public static void renderFirstPerson(RenderHandEvent event) {
		SparklerHand.render(event);
	}

	public static boolean matchesView(CameraType camera, boolean localCamera, boolean firstPersonPass) {
		return HeldEffects.matchesView(camera, localCamera, firstPersonPass);
	}

	public static boolean matchesView(Minecraft minecraft, Player player, boolean firstPersonPass) {
		return HeldEffects.matchesView(minecraft, player, firstPersonPass);
	}

	public static void renderTubeLaunch(HeldTubeLaunchPayload payload) {
		HeldEffects.launchTube(payload);
	}
}
