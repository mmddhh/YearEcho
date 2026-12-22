package top.ctnstudio.yearecho.events;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.decoration.PaperPayload;
import top.ctnstudio.yearecho.common.firework.ShowPayload;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSync;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload;
import top.ctnstudio.yearecho.network.clientbound.FireworkBurstPayload;
import top.ctnstudio.yearecho.network.clientbound.GuidePayload;
import top.ctnstudio.yearecho.network.clientbound.HeldTubeLaunchPayload;
import top.ctnstudio.yearecho.network.clientbound.TwoStageBurstPayload;
import top.ctnstudio.yearecho.network.clientbound.RocketChairBloomPayload;
import top.ctnstudio.yearecho.network.serverbound.RocketChairInputPayload;
import top.ctnstudio.yearecho.network.serverbound.SealEnvelopePayload;

@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class FirecrackerPayloadEvents {
	public static void registerServerbound(RegisterPayloadHandlersEvent event) {
		SealEnvelopePayload.register(event);
		PaperPayload.register(event);
		ShowPayload.register(event);
		GrainMessage.register(event);
		RocketChairInputPayload.register(event);
	}

	@SubscribeEvent
	public static void registerPayload(RegisterPayloadHandlersEvent event) {
		registerServerbound(event);
		GrainSync.register(event, (packet, context) -> {
		});
		GrainMessage.Action.register(event, (packet, context) -> {
		});
		GuidePayload.register(event, (payload, context) -> {
			throw new IllegalStateException("Clientbound guide received on a dedicated server");
		});
		HeldTubeLaunchPayload.register(event, (payload, context) -> {
			throw new IllegalStateException("Clientbound tube launch received on a dedicated server");
		});
		FirecrackerBurstPayload.register(event, (payload, context) -> {
			throw new IllegalStateException("Clientbound firecracker effect received on a dedicated server");
		});
		RocketChairBloomPayload.register(event, (payload, context) -> {
			throw new IllegalStateException("Clientbound chair effect received on a dedicated server");
		});
		FireworkBurstPayload.register(event, (payload, context) -> {
			throw new IllegalStateException("Clientbound firework effect received on a dedicated server");
		});
		TwoStageBurstPayload.register(event, (payload, context) -> {
			throw new IllegalStateException("Clientbound two-stage firecracker effect received on a dedicated server");
		});
	}
}
