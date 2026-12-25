package top.ctnstudio.yearecho.events.client;

import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import top.ctnstudio.yearecho.client.decoration.PyroVisuals;

import net.minecraft.ChatFormatting;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import top.ctnstudio.yearecho.client.decoration.BigRedModel;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.api.client.HeldItemRenderApi;
import top.ctnstudio.yearecho.client.decoration.BasinHeadwear;
import top.ctnstudio.yearecho.client.decoration.FirstPersonParticleManager;
import top.ctnstudio.yearecho.client.decoration.FixtureRenderer;
import top.ctnstudio.yearecho.client.decoration.LighterModel;
import top.ctnstudio.yearecho.client.decoration.PaperRenderer;
import top.ctnstudio.yearecho.client.decoration.SparklerModel;
import top.ctnstudio.yearecho.client.effect.CrossfadeLoopSound;
import top.ctnstudio.yearecho.client.effect.IgnitionSparks;
import top.ctnstudio.yearecho.client.effect.firecracker.FirecrackerEffects;
import top.ctnstudio.yearecho.client.effect.firecracker.PaperDebris;
import top.ctnstudio.yearecho.client.effect.firecracker.PaperDebrisRenderer;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;
import top.ctnstudio.yearecho.client.firework.BloomEffects;
import top.ctnstudio.yearecho.client.firework.WorkbenchScreen;
import top.ctnstudio.yearecho.client.festival.FestivalBook;
import top.ctnstudio.yearecho.client.firecracker.BigRedFirecrackerControls;
import top.ctnstudio.yearecho.client.granular.GrainControls;
import top.ctnstudio.yearecho.client.render.blockentity.FuseWireBlockEntityRenderer;
import top.ctnstudio.yearecho.client.render.blockentity.PorcelainPlateBlockEntityRenderer;
import top.ctnstudio.yearecho.client.render.entity.BigRedFirecrackerRenderer;
import top.ctnstudio.yearecho.client.render.entity.FirecrackerChainRenderer;
import top.ctnstudio.yearecho.client.render.entity.FireworkTubeRenderer;
import top.ctnstudio.yearecho.client.render.entity.FlyingBasinRenderer;
import top.ctnstudio.yearecho.client.render.entity.LargeFireworkTubeRenderer;
import top.ctnstudio.yearecho.client.render.entity.NianBeastRenderer;
import top.ctnstudio.yearecho.client.render.entity.PhysicsItemRenderer;
import top.ctnstudio.yearecho.client.render.entity.ThrownFirecrackerRenderer;
import top.ctnstudio.yearecho.client.render.entity.TwoStageFirecrackerRenderer;
import top.ctnstudio.yearecho.client.render.geo.CaishenRenderer;
import top.ctnstudio.yearecho.client.render.granular.GranularPass;
import top.ctnstudio.yearecho.client.gui.hud.BasinOverlay;
import top.ctnstudio.yearecho.client.gui.hud.RocketChairHud;
import top.ctnstudio.yearecho.client.render.item.FirecrackerFuseBar;
import top.ctnstudio.yearecho.client.render.item.RocketChairItemRenderer;
import top.ctnstudio.yearecho.client.render.placement.PropPlacementPreview;
import top.ctnstudio.yearecho.client.render.trajectory.FirecrackerTrajectoryPreview;
import top.ctnstudio.yearecho.world.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.world.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.world.block.firework.ShowBlock;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSync;
import top.ctnstudio.yearecho.world.item.firecracker.BigRedFirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerChainItem;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.events.FirecrackerPayloadEvents;
import top.ctnstudio.yearecho.events.FirecrackerWorldEvents;
import top.ctnstudio.yearecho.events.PlayerInteractionEvents;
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
import top.ctnstudio.yearecho.client.firework.RocketChairClient;
import top.ctnstudio.yearecho.client.render.entity.RocketChairRenderer;
import top.ctnstudio.yearecho.network.clientbound.RocketChairBloomPayload;
import top.ctnstudio.yearecho.client.decoration.RocketChairExhaust;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsItemEntity;

@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.CLIENT)
public class FirecrackerClientEvents {
	@SubscribeEvent
	public static void reloadPyro(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) PyroVisuals::reload);
		event.registerReloadListener((ResourceManagerReloadListener) RocketChairExhaust::reload);
	}

	@SubscribeEvent
	public static void clientSetup(FMLClientSetupEvent event) {
		FestivalGiftClient.setup(event);
		event.enqueueWork(() -> {
			PlayerInteractionEvents.setPaperEditor(PaperRenderer::open);
			ShowBlock.setWorkbenchOpener(WorkbenchScreen::open);
			FireworkTubeEntity.setRocketBloom(BloomEffects::physical);
			GranularPass.prepare();
		});
		event.enqueueWork(() -> ItemProperties.register(
				YearEchoItems.FIREWORK_SPARKLER.get(),
				YearEcho.id("lit"),
				(stack, level, entity, seed) -> SparklerItem.isLit(stack) ? 1.0F : 0.0F));
		event.enqueueWork(() -> ItemProperties.register(
				YearEchoItems.INCENSE.get(),
				YearEcho.id("lit"),
				(stack, level, entity, seed) -> IncenseItem.isLit(stack) ? 1.0F : 0.0F));
	}

	@SubscribeEvent
	public static void entityTick(EntityTickEvent.Post event) {
		var entity = event.getEntity();
		if (!entity.level().isClientSide()) {
			FirecrackerWorldEvents.afterServerEntityTick(event);
			return;
		}

		FirecrackerEffects.tickSparks(entity);
		IgnitionSparks.tick(entity);
		FireworkEffects.tickFlightEffects(entity);
		if (entity instanceof RocketChairEntity chair) {
			RocketChairExhaust.tick(chair);
		}
	}

	@SubscribeEvent
	public static void interact(InputEvent.InteractionKeyMappingTriggered event) {
		if (event.isUseItem()) {
			BigRedFirecrackerControls.use(event);
		}
		if (event.isAttack()) {
			GrainControls.toss(event);
			// 物理掉落物需要能被瞄准以便右键拾取，但服务端会踢出攻击掉落物的玩家。
			if (Minecraft.getInstance().hitResult instanceof EntityHitResult hit
					&& hit.getEntity() instanceof PhysicsItemEntity) {
				event.setCanceled(true);
			}
		}
	}

	@SubscribeEvent
	public static void renderSparklerHand(RenderHandEvent event) {
		var player = Minecraft.getInstance().player;
		if (player != null && GranularPass.worldHeld(player, event.getItemStack())) {
			event.setCanceled(true);
		} else {
			HeldItemRenderApi.renderFirstPerson(event);
		}
	}

	@SubscribeEvent
	public static void resizeGrains(InputEvent.MouseScrollingEvent event) {
		GrainControls.resize(event);
	}

	@SubscribeEvent
	public static void cockpit(ViewportEvent.ComputeCameraAngles event) {
		RocketChairClient.camera(event);
	}

	@SubscribeEvent
	public static void rocketChairFov(ViewportEvent.ComputeFov event) {
		RocketChairClient.fov(event);
	}

	@SubscribeEvent
	public static void beforeClientTick(ClientTickEvent.Pre event) {
		RocketChairClient.tick(event);
	}

	@SubscribeEvent
	public static void afterClientTick(ClientTickEvent.Post event) {
		BloomEffects.tick(event);
		CrossfadeLoopSound.tick();
		PaperDebris.tick();
	}

	@SubscribeEvent
	public static void clearPlacementPreview(ClientPlayerNetworkEvent.LoggingOut event) {
		CrossfadeLoopSound.clear();
		FirstPersonParticleManager.clear();
		GranularPass.clear();
		PaperDebris.clear();
		PropPlacementPreview.clear();
	}

	@SubscribeEvent
	public static void renderLevel(RenderLevelStageEvent event) {
		GrainControls.preview(event);
		GranularPass.finish(event);
		FixtureRenderer.preview(event);
		PaperRenderer.preview(event);
		PropPlacementPreview.render(event);
		FirecrackerTrajectoryPreview.render(event);
		PaperDebrisRenderer.render(event);
	}

	@SubscribeEvent
	public static void registerPayload(RegisterPayloadHandlersEvent event) {
		FirecrackerPayloadEvents.registerServerbound(event);
		GrainSync.register(event, (packet, context) -> GranularPass.snapshot(context.player().level(), packet));
		GrainMessage.Action.register(event, (packet, context) -> GranularPass.action(context.player().level(), packet));
		GuidePayload.register(event, (payload, context) -> FestivalBook.open(payload));
		HeldTubeLaunchPayload.register(event, (payload, context) -> HeldItemRenderApi.renderTubeLaunch(payload));
		FirecrackerBurstPayload.register(event, (payload, context) ->
				FirecrackerEffects.burst(context.player().level(), payload.position(), payload.style()));
		RocketChairBloomPayload.register(event, (payload, context) -> RocketChairClient.bloom(payload));
		FireworkBurstPayload.register(event, (payload, context) ->
				FireworkEffects.burst(context.player().level(), payload.position(), payload.large(), payload.explosions()));
		TwoStageBurstPayload.register(event, (payload, context) ->
				FireworkEffects.twoStageBurst(context.player().level(), payload.position(), payload.aerial(), payload.explosions()));
	}

	@SubscribeEvent
	public static void registerDecorations(RegisterItemDecorationsEvent event) {
		IItemDecorator fuseBar = (graphics, font, stack, itemX, itemY) -> {
			FirecrackerFuseBar.draw(graphics, stack, itemX + 2, itemY + 13);
			return false;
		};
		event.register(YearEchoItems.FIRECRACKER_NORMAL.get(), fuseBar);
		event.register(YearEchoItems.FIRECRACKER_MATCH.get(), fuseBar);
		event.register(YearEchoItems.FIRECRACKER_LARGE.get(), fuseBar);
		event.register(YearEchoItems.FIRECRACKER_CHAIN.get(), fuseBar);
		event.register(YearEchoItems.FIREWORK_TUBE_LONG.get(), fuseBar);
		event.register(YearEchoItems.FIREWORK_SPARKLER.get(), fuseBar);
	}

	@SubscribeEvent
	public static void registerChairRenderers(RegisterClientExtensionsEvent event) {
		event.registerItem(new RocketChairItemRenderer(false), YearEchoItems.OAK_ROCKET_CHAIR.get());
		event.registerItem(new RocketChairItemRenderer(true), YearEchoItems.BAMBOO_ROCKET_CHAIR.get());
	}

	@SubscribeEvent
	public static void itemTooltip(ItemTooltipEvent event) {
		appendBurnInfo(event);
		appendItemState(event);
		var stack = event.getItemStack();
		OperationHints.append(stack, event.getToolTip(), stack.has(YearEchoDataComponents.FUSE.get()), Screen::hasShiftDown);
	}

	private static void appendBurnInfo(ItemTooltipEvent event) {
		var stack = event.getItemStack();
		if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FuseWireBlock wire) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.fuse_speed", wire.tier().burnTicks())
					.withStyle(ChatFormatting.GRAY));
		}
		if (stack.is(YearEchoItems.BIG_RED_FIRECRACKER.get())) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.big_red",
							BigRedFirecrackerItem.remaining(stack), BigRedFirecracker.CAPACITY)
					.withStyle(ChatFormatting.GRAY));
		}
		if (stack.is(YearEchoItems.FIRECRACKER_CHAIN.get())) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.firecracker_chain",
							FirecrackerChainItem.remaining(stack), FirecrackerChainItem.capacity())
					.withStyle(ChatFormatting.GRAY));
		}
		if (ShowItems.isSpentTube(stack)) {
			event.getToolTip().add(Component.translatable("tooltip.yearecho.empty_tube").withStyle(ChatFormatting.GRAY));
		}
	}

	private static void appendItemState(ItemTooltipEvent event) {
		var stack = event.getItemStack();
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
		event.registerAbove(VanillaGuiLayers.HOTBAR, YearEcho.id("rocket_chair_hud"), RocketChairHud::render);
		event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS,
				YearEcho.id("basin_overlay"),
				BasinOverlay::render);
	}

	@SubscribeEvent
	public static void bakeHeldModels(EntityRenderersEvent.AddLayers event) {
		var resources = Minecraft.getInstance().getResourceManager();
		BasinHeadwear.reload(resources);
		SparklerModel.reload(resources);
		BigRedModel.reload(resources);
		LighterModel.reload(resources);
	}

	@SubscribeEvent
	public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.PORCELAIN_PLATE.get(), PorcelainPlateBlockEntityRenderer::new);
		CaishenRenderer.register(event);
		FestivalGiftClient.renderers(event);
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), ThrownFirecrackerRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_LARGE.get(), context -> new ThrownFirecrackerRenderer(context, true));
		event.registerEntityRenderer(YearEchoEntityTypes.BIG_RED_FIRECRACKER.get(), BigRedFirecrackerRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_SNAP.get(), ThrownItemRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.ROCKET_CHAIR.get(), RocketChairRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_TUBE_NORMAL.get(), FireworkTubeRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_TUBE_LONG.get(), context -> new FireworkTubeRenderer(context, "firework_tube_long"));
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_ROCKET.get(), context -> new FireworkTubeRenderer(context, "firework_rocket"));
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_TWO_STAGE.get(), TwoStageFirecrackerRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIRECRACKER_CHAIN.get(), FirecrackerChainRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(), LargeFireworkTubeRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.FLYING_BASIN.get(), FlyingBasinRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.NIAN_BEAST.get(), NianBeastRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.PHYSICS_ITEM.get(), PhysicsItemRenderer::new);
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.FUSE_WIRE.get(), FuseWireBlockEntityRenderer::new);
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.PAPER.get(), context -> new PaperRenderer());
		event.registerBlockEntityRenderer(YearEchoBlockEntityTypes.FESTIVAL_FIXTURE.get(), context -> new FixtureRenderer());
	}
}
