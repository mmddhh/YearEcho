package top.ctnstudio.yearecho;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import top.ctnstudio.yearecho.network.instrument.ModNetwork;
import top.ctnstudio.yearecho.network.instrument.EnsembleSession;
import top.ctnstudio.yearecho.network.instrument.VillagerInstruments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import top.ctnstudio.yearecho.registry.EnvelopeMenus;
import top.ctnstudio.yearecho.registry.GuzhengMenus;
import top.ctnstudio.yearecho.registry.YearEchoBlockEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoCreativeModeTabs;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoRecipeSerializers;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

@Mod(YearEcho.MOD_ID)
public class YearEcho {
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
		modBus.addListener(ModNetwork::register);
		NeoForge.EVENT_BUS.addListener(VillagerInstruments::interactAt);
		NeoForge.EVENT_BUS.addListener(VillagerInstruments::interact);
		NeoForge.EVENT_BUS.addListener(EnsembleSession::tick);
		NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> EnsembleSession.clear(event.getServer()));
		modBus.addListener(YearEcho::commonSetup);
		YearEchoCriteriaTriggers.TRIGGERS.register(modBus);
		YearEchoRecipeSerializers.SERIALIZERS.register(modBus);
		YearEchoCreativeModeTabs.register(modBus);
	}

	private static void commonSetup(FMLCommonSetupEvent event) {
		event.enqueueWork(() -> DispenserBlock.registerProjectileBehavior(YearEchoItems.FIRECRACKER_SNAP.get()));
	}

	public static ResourceLocation id(String path) {
		return id(MOD_ID, path);
	}

	public static ResourceLocation id(String namespace, String path) {
		return ResourceLocation.fromNamespaceAndPath(namespace, path);
	}
}
