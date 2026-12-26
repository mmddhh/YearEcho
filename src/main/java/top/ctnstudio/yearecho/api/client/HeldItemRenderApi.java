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
public class HeldItemRenderApi {
	/** 按当前手臂和手持物调整模型姿势。 */
	public static void animateArm(ModelPart arm, ItemStack stack, boolean left, float time, float pitch) {
		HeldEffects.pose(arm, stack, left, time, pitch);
	}

	/** 绘制第三人称手持物，返回 true 表示本次绘制已接管。 */
	public static boolean renderThirdPerson(Player player, ItemStack stack, HumanoidArm arm,
	                                        PoseStack poses, MultiBufferSource buffers, int light) {
		return HeldEffects.thirdPerson(player, stack, arm, poses, buffers, light);
	}

	/** 在手部渲染事件中提交第一人称物品及其绑定特效。 */
	public static void renderFirstPerson(RenderHandEvent event) {
		SparklerHand.render(event);
	}

	/** 判断相机视角和当前渲染阶段是否一致。 */
	public static boolean matchesView(CameraType camera, boolean localCamera, boolean firstPersonPass) {
		return HeldEffects.matchesView(camera, localCamera, firstPersonPass);
	}

	/** 按玩家与当前相机的关系选择手部或世界渲染路径。 */
	public static boolean matchesView(Minecraft minecraft, Player player, boolean firstPersonPass) {
		return HeldEffects.matchesView(minecraft, player, firstPersonPass);
	}

	/** 按发射者和持筒手定位本次发射效果。 */
	public static void renderTubeLaunch(HeldTubeLaunchPayload payload) {
		HeldEffects.launchTube(payload);
	}
}
