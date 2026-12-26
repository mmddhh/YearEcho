package top.ctnstudio.yearecho;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import top.ctnstudio.yearecho.registry.*;
import top.ctnstudio.yearecho.events.FestivalChildAttributes;
import top.ctnstudio.yearecho.network.serverbound.SealEnvelopePayload;
import top.ctnstudio.yearecho.network.instrument.ModNetwork;
import top.ctnstudio.yearecho.network.instrument.EnsembleSession;
import top.ctnstudio.yearecho.network.instrument.VillagerInstruments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@Mod(YearEcho.MOD_ID)
public final class YearEcho {
	public static final String MOD_ID = "yearecho";

	public YearEcho(IEventBus modBus) {
		YearEchoDataComponents.COMPONENTS.register(modBus);
		YearEchoBlocks.BLOCKS.register(modBus);
		YearEchoItems.ITEMS.register(modBus);
		YearEchoSounds.SOUNDS.register(modBus);
		YearEchoBlockEntityTypes.BLOCK_ENTITIES.register(modBus);
		YearEchoEntityTypes.ENTITIES.register(modBus);
		GuzhengMenus.MENUS.register(modBus);
		EnvelopeMenus.MENUS.register(modBus);
		modBus.addListener(FestivalChildAttributes::register);
		modBus.addListener(SealEnvelopePayload::register);
		modBus.addListener(ModNetwork::register);
		NeoForge.EVENT_BUS.addListener(VillagerInstruments::interactAt);
		NeoForge.EVENT_BUS.addListener(VillagerInstruments::interact);
		NeoForge.EVENT_BUS.addListener(EnsembleSession::tick);
		NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> EnsembleSession.clear(event.getServer()));
		YearEchoCriteriaTriggers.TRIGGERS.register(modBus);
		YearEchoRecipeSerializers.SERIALIZERS.register(modBus);
		YearEchoCreativeModeTabs.register(modBus);
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
