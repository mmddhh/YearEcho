package top.ctnstudio.yearecho.events.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.Fireworks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.client.decoration.BasinHeadwear;
import top.ctnstudio.yearecho.client.decoration.FixtureRenderer;
import top.ctnstudio.yearecho.client.decoration.HeldEffects;
import top.ctnstudio.yearecho.client.decoration.PaperRenderer;
import top.ctnstudio.yearecho.client.decoration.SparklerHand;
import top.ctnstudio.yearecho.client.decoration.SparklerModel;
import top.ctnstudio.yearecho.client.effect.IgnitionSparks;
import top.ctnstudio.yearecho.client.effect.firecracker.FirecrackerEffects;
import top.ctnstudio.yearecho.client.effect.firecracker.PaperDebris;
import top.ctnstudio.yearecho.client.effect.firecracker.PaperDebrisRenderer;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;
import top.ctnstudio.yearecho.client.festival.FestivalBook;
import top.ctnstudio.yearecho.client.granular.VesselIcon;
import top.ctnstudio.yearecho.client.render.blockentity.FuseWireBlockEntityRenderer;
import top.ctnstudio.yearecho.client.render.entity.*;
import top.ctnstudio.yearecho.client.render.geo.CaishenRenderer;
import top.ctnstudio.yearecho.client.render.geo.FirecrackerBlockGeoRenderer;
import top.ctnstudio.yearecho.client.render.geo.GeoPropBlockRenderer;
import top.ctnstudio.yearecho.client.render.granular.GranularPass;
import top.ctnstudio.yearecho.client.render.hud.BasinOverlay;
import top.ctnstudio.yearecho.client.render.item.FirecrackerFuseBar;
import top.ctnstudio.yearecho.client.render.placement.PropPlacementPreview;
import top.ctnstudio.yearecho.client.render.trajectory.FirecrackerTrajectoryPreview;
import top.ctnstudio.yearecho.common.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.common.decoration.IncenseItem;
import top.ctnstudio.yearecho.common.decoration.PaperItem;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSync;
import top.ctnstudio.yearecho.common.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.events.FirecrackerWorldEvents;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload;
import top.ctnstudio.yearecho.network.clientbound.FireworkBurstPayload;
import top.ctnstudio.yearecho.network.clientbound.GuidePayload;
import top.ctnstudio.yearecho.network.clientbound.HeldTubeLaunchPayload;
import top.ctnstudio.yearecho.network.clientbound.TwoStageBurstPayload;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;

@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.CLIENT)
public class FirecrackerClientEvents {
	@SubscribeEvent
	public static void clientSetup(FMLClientSetupEvent event) {
		FestivalGiftClient.setup(event);
		event.enqueueWork(GranularPass::prepare);
		event.enqueueWork(() -> ItemProperties.register(
				YearEchoItems.FIREWORK_SPARKLER.get(),
				YearEcho.id("lit"),
				(stack, level, entity, seed) -> SparklerItem.isLit(stack) ? 1.0F : 0.0F));
	}

	@SubscribeEvent
	public static void entityTick(EntityTickEvent.Post event) {
		FirecrackerWorldEvents.itemTicked(event);
		FirecrackerEffects.tickSparks(event.getEntity());
		IgnitionSparks.tick(event.getEntity());
		FireworkEffects.tickFlightEffects(event.getEntity());
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void captureFieldOfView(ViewportEvent.ComputeFov event) {
		HeldEffects.fieldOfView(event.usedConfiguredFov(), event.getFOV());
	}

	@SubscribeEvent
	public static void renderSparklerHand(RenderHandEvent event) {
		var player = Minecraft.getInstance().player;
		if (player != null && GranularPass.worldHeld(player, event.getItemStack())) event.setCanceled(true);
		else SparklerHand.render(event);
	}

	@SubscribeEvent
	public static void editPaper(PlayerInteractEvent.RightClickBlock event) {
		PaperRenderer.open(event);
	}


	@SubscribeEvent
	public static void tickPaper(ClientTickEvent.Post event) {
		PaperDebris.tick();
	}

	@SubscribeEvent
	public static void clearPlacementPreview(ClientPlayerNetworkEvent.LoggingOut event) {
		GranularPass.clear();
		PaperDebris.clear();
		PropPlacementPreview.clear();
	}

	@SubscribeEvent
	public static void granularPass(RenderLevelStageEvent event) {
		GranularPass.finish(event);
	}

	@SubscribeEvent
	public static void renderPreviews(RenderLevelStageEvent event) {
		FixtureRenderer.preview(event);
		PaperRenderer.preview(event);
		PropPlacementPreview.render(event);
		FirecrackerTrajectoryPreview.render(event);
		PaperDebrisRenderer.render(event);
	}

	@SubscribeEvent
	public static void registerPayload(RegisterPayloadHandlersEvent event) {
		GrainSync.register(event, (packet, context) -> GranularPass.snapshot(context.player().level(), packet));
		GrainMessage.Action.register(event, (packet, context) -> GranularPass.action(context.player().level(), packet));
		GuidePayload.register(event, (payload, context) -> FestivalBook.open(payload));
		HeldTubeLaunchPayload.register(event, (payload, context) -> HeldEffects.launchTube(payload));
		FirecrackerBurstPayload.register(event, (payload, context) ->
				FirecrackerEffects.burst(context.player().level(), payload.position(), payload.style()));
		FireworkBurstPayload.register(event, (payload, context) ->
				FireworkEffects.burst(context.player().level(), payload.position(), payload.large(), payload.explosions()));
		TwoStageBurstPayload.register(event, (payload, context) ->
				FireworkEffects.twoStageBurst(context.player().level(), payload.position(), payload.aerial(), payload.explosions()));
	}

	@SubscribeEvent
	public static void registerDecorations(RegisterItemDecorationsEvent event) {
		var contents = new VesselIcon();
		event.register(YearEchoItems.DUSTPAN.get(), contents);
		event.register(YearEchoItems.IRON_BASIN.get(), contents);
		IItemDecorator fuseBar = (graphics, font, stack, itemX, itemY) -> {
			FirecrackerFuseBar.draw(graphics, stack, itemX + 2, itemY + 13);
			return false;
		};
		event.register(YearEchoItems.FIRECRACKER_NORMAL.get(), fuseBar);
		event.register(YearEchoItems.FIRECRACKER_MATCH.get(), fuseBar);
		event.register(YearEchoItems.FIREWORK_SPARKLER.get(), fuseBar);
	}

	@SubscribeEvent
	public static void showWaterproofTooltip(ItemTooltipEvent event) {
		var stack = event.getItemStack();
		if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FuseWireBlock wire) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.fuse_speed", wire.tier().burnTicks())
					.withStyle(ChatFormatting.GRAY));
		}
		if (ShowItems.isSpentTube(stack)) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.empty_tube").withStyle(ChatFormatting.GRAY));
		}
		if (IncenseItem.isLit(stack)) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.incense_lit").withStyle(ChatFormatting.GOLD));
		}
		if (stack.getItem() instanceof PaperItem && !PaperItem.read(stack).isEmpty()) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.drawn").withStyle(ChatFormatting.GOLD));
		}
		if (FirecrackerWaterproof.canCoat(stack)) {
			if (FirecrackerWaterproof.hasCoating(stack)) {
				event.getToolTip().add(Component.translatable(FirecrackerWaterproof.COATED_TOOLTIP)
						.withStyle(ChatFormatting.AQUA));
			} else {
				event.getToolTip().add(Component.translatable(FirecrackerWaterproof.COATING_HINT)
						.withStyle(ChatFormatting.GRAY));
			}
		}
		if (stack.is(YearEchoItemTags.FIREWORK_TUBES)) {
			Fireworks fireworks = stack.get(DataComponents.FIREWORKS);
			if (fireworks != null) {
				fireworks.addToTooltip(event.getContext(), event.getToolTip()::add, event.getFlags());
			}
		}
	}

	@SubscribeEvent
	public static void registerGuiLayers(RegisterGuiLayersEvent event) {
		event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS,
				YearEcho.id("basin_overlay"),
				BasinOverlay::render);
	}

	@SubscribeEvent
	public static void bakeHeldModels(EntityRenderersEvent.AddLayers event) {
		var resources = Minecraft.getInstance().getResourceManager();
		BasinHeadwear.reload(resources);
		SparklerModel.reload(resources);
	}

	@SubscribeEvent
	public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		CaishenRenderer.register(event);
		FestivalGiftClient.renderers(event);
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), ThrownFirecrackerRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_LARGE.get(), context -> new ThrownFirecrackerRenderer(context, true));
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_SNAP.get(), ThrownSnapCrackerRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_TUBE_NORMAL.get(), FireworkTubeRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_TUBE_LONG.get(), context -> new FireworkTubeRenderer(context, "firework_tube_long"));
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_ROCKET.get(), context -> new FireworkTubeRenderer(context, "firework_rocket"));
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_TWO_STAGE.get(), TwoStageFirecrackerRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_CHAIN.get(),
				context -> new FirecrackerChainRenderer(context));
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(), LargeFireworkTubeRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FLYING_BASIN.get(), FlyingBasinRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.GRANULAR_PILE.get(), GranularRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.NIAN_BEAST.get(), NianBeastRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.PHYSICS_ITEM.get(), PhysicsItemRenderer::new);
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.FIRECRACKER_NORMAL.get(), FirecrackerBlockGeoRenderer::new);
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.GEO_PROP.get(), GeoPropBlockRenderer::new);
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.FUSE_WIRE.get(), FuseWireBlockEntityRenderer::new);
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.PAPER.get(), context -> new PaperRenderer());
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.FESTIVAL_FIXTURE.get(), context -> new FixtureRenderer());
	}
}
