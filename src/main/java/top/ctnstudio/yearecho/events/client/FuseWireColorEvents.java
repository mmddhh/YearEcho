package top.ctnstudio.yearecho.events.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.CLIENT)
public class FuseWireColorEvents {
	@SubscribeEvent
	public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
		event.register((state, level, pos, tintIndex) ->
						tintIndex == 0 && state.getBlock() instanceof FuseWireBlock wire
								? 0xFF000000 | wire.tier().colorRgb() : -1,
				YearEchoBlocks.GREEN_FUSE.get(), YearEchoBlocks.YELLOW_FUSE.get(), YearEchoBlocks.RED_FUSE.get(), YearEchoBlocks.WHITE_FUSE.get());
	}
}
