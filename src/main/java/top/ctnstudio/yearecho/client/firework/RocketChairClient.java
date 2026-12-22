package top.ctnstudio.yearecho.client.firework;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shape;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shot;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.network.clientbound.RocketChairBloomPayload;
import top.ctnstudio.yearecho.network.serverbound.RocketChairInputPayload;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.CLIENT)
public final class RocketChairClient {
	private static final KeyMapping EXIT = new KeyMapping("key.yearecho.rocket_chair_dismount", GLFW.GLFW_KEY_G, "key.categories.yearecho");
	private static final ResourceLocation OAK = YearEcho.id("textures/gui/rocket_chair_oak.png");
	private static final ResourceLocation BAMBOO = YearEcho.id("textures/gui/rocket_chair_bamboo.png");
	private static RocketChairEntity mounted;
	private static float fov, oldFov;

	@SubscribeEvent
	public static void keys(RegisterKeyMappingsEvent event) {
		event.register(EXIT);
	}

	@SubscribeEvent
	public static void tick(ClientTickEvent.Pre event) {
		var mc = Minecraft.getInstance();
		var player = mc.player;
		boolean exit = false;
		while (EXIT.consumeClick()) { exit = true; }
		if (player == null || !(player.getVehicle() instanceof RocketChairEntity chair)) {
			mounted = null;
			fov = oldFov = 0;
			return;
		}
		if (mc.isPaused()) { return; }
		if (mounted != chair) {
			mounted = chair;
			var hint = Component.translatable("message.yearecho.rocket_chair.dismount", EXIT.getTranslatedKeyMessage());
			mc.gui.setOverlayMessage(hint, false);
		}
		var keys = mc.options;
		int steer = (keys.keyRight.isDown() ? 1 : 0) - (keys.keyLeft.isDown() ? 1 : 0);
		var input = new RocketChairInputPayload(keys.keyUp.isDown(),
				keys.keyDown.isDown(), steer, player.getYRot(), keys.keyJump.isDown(), exit);
		if (!exit) {
			chair.control(input);
		}
		PacketDistributor.sendToServer(input);
		oldFov = fov;
		fov = Mth.lerp(0.22F, fov, Math.min(14, chair.boost() * 9 + Math.max(0, chair.heat() - 50) * 0.07F));
	}

	public static Quaternionf cockpitRotation(Player player, RocketChairEntity chair, float partial) {
		float yaw = Mth.clamp(Mth.wrapDegrees(player.getViewYRot(partial) - chair.headingYaw(partial)), -55F, 55F);
		float pitch = Mth.clamp(player.getViewXRot(partial), -75F, 75F);
		float strength = chair.impact() * 2.2F + Math.abs(chair.recoil(partial)) * 0.035F + (chair.heat() >= 80 ? 0.42F : 0);
		pitch += strength * Mth.sin((chair.tickCount + partial) * 2.6F);
		return chair.attitude(partial).rotateY(Mth.PI - yaw * Mth.DEG_TO_RAD).rotateX(-pitch * Mth.DEG_TO_RAD).normalize();
	}

	@SubscribeEvent
	public static void fov(ViewportEvent.ComputeFov event) {
		if (mounted != null && !event.getCamera().isDetached() && event.usedConfiguredFov()) {
			event.setFOV(event.getFOV() + Mth.lerp((float) event.getPartialTick(), oldFov, fov));
		}
	}

	public static void animate(HumanoidModel<?> model, Player player, RocketChairEntity chair, float time) {
		float partial = time - player.tickCount;
		float lean = Mth.clamp(chair.bank(partial) / 10F, -1, 1);
		float g = Mth.clamp(chair.recoil(partial) / 20 + chair.boost() * 0.14F, 0, 1);
		model.body.xRot = -0.25F * g;
		model.body.zRot = -0.12F * lean;
		float pitch = player.getViewXRot(partial) * Mth.DEG_TO_RAD;
		float yaw = Mth.wrapDegrees(player.getViewYRot(partial) - chair.headingYaw(partial)) * Mth.DEG_TO_RAD;
		model.head.xRot = Mth.clamp(pitch - g * 0.28F, -0.7F, 0.7F);
		model.head.yRot = Mth.clamp(yaw + lean * 0.24F, -1, 1);
		model.hat.copyFrom(model.head);
		model.leftLeg.xRot = model.rightLeg.xRot = -1.41F - 0.24F * g;
		if (chair.heat() >= 85 || chair.mode() >= RocketChairEntity.OVERHEAT_SPIN) {
			float wave = Mth.sin(time * 1.25F);
			model.leftArm.xRot = -2.8F + wave * 0.55F;
			model.rightArm.xRot = -2.8F - wave * 0.55F;
			model.leftArm.zRot = -0.6F + wave * 0.4F;
			model.rightArm.zRot = 0.6F + wave * 0.4F;
			model.leftLeg.xRot += wave * 0.65F;
			model.rightLeg.xRot -= wave * 0.65F;
			return;
		}
		model.leftArm.xRot = -0.72F;
		model.leftArm.zRot = -0.24F;
		model.rightArm.xRot = -0.5F + 1.6F * g;
		model.rightArm.zRot = 0.15F + g * 0.65F;
	}

	public static void hud(GuiGraphics graphics, DeltaTracker delta) {
		var mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.player == null || !(mc.player.getVehicle() instanceof RocketChairEntity chair)) return;
		var texture = chair.bamboo() ? BAMBOO : OAK;
		int cx = graphics.guiWidth() / 2;
		int top = graphics.guiHeight() - 68;
		int right = cx + 97 + (chair.heat() >= 80 ? (chair.tickCount % 2 == 0 ? 1 : -1) : 0);
		boolean flash = (chair.tickCount & 2) == 0;
		gauge(graphics, texture, cx - 115, top, chair.fuel(), false, flash);
		gauge(graphics, texture, right, top, chair.heat(), true, flash);
		graphics.drawCenteredString(mc.font, "+" + Math.round(chair.boost() * 100) + "%", right + 9, top - 10, 0xfff5c5);
	}

	private static void gauge(GuiGraphics g, ResourceLocation texture, int x, int y, float percent, boolean heat, boolean flash) {
		boolean warning = heat ? percent >= 80 : percent <= 10;
		if (warning && flash) g.setColor(1, 0.26F, 0.26F, 1);
		g.blit(texture, x, y, heat ? 18 : 0, 0, 18, 64, 64, 64);
		int filled = Math.round(52 * percent / 100);
		g.blit(texture, x + 4, y + 58 - filled, heat ? 46 : 36, 52 - filled, 10, filled, 64, 64);
		if (heat) g.blit(texture, x + 2, y + 31, 20, 31, 14, 2, 64, 64);
		if (warning && flash) g.setColor(1, 1, 1, 1);
		if (warning) g.blit(texture, x + 5, y + 9, 56, heat ? 8 : 0, 8, 8, 64, 64);
	}

	public static void bloom(RocketChairBloomPayload packet) {
		var level = Minecraft.getInstance().level;
		var center = packet.position();
		var program = FireworkProgram.decode(ShowItems.data(packet.star()));
		var shot = program != null ? program.shot(0) : ShowItems.initial(packet.star());
		boolean large = packet.large();
		var shape = packet.star().isEmpty() ? Shape.CHRYSANTHEMUM : shot.shape();
		BloomEffects.start(level, center, new Shot(shape, shot.primary(), shot.secondary(), shot.fade(), shot.trail(), shot.flicker(),
				shot.flight(), shot.speed(), large ? 36 : 4, large ? 240 : 40, large ? 54 : 14, shot.trigger(), shot.action(), shot.pattern()));
		if (packet.star().isEmpty()) {
			BloomEffects.start(level, center, new Shot(Shape.STAR, FireworkProgram.GOLD, FireworkProgram.RED, FireworkProgram.GOLD,
					true, true, 2, 10, 20, 140, 40, shot.trigger(), shot.action(), shot.pattern()));
		} else if (large) {
			FireworkEffects.stars(level, center, Vec3.ZERO, ShowItems.inherited(packet.star()).explosions());
		}
		level.playLocalSound(center.x, center.y, center.z, YearEchoSounds.FIREWORK_BURST.get(),
				SoundSource.AMBIENT, large ? 1.0F : 0.7F, large ? 0.75F : 1.3F, true);
	}
}
