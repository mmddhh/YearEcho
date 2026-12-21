package top.ctnstudio.yearecho.common.gameplay.granular;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import top.ctnstudio.yearecho.YearEcho;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class GrainClear {
	private GrainClear() {
	}

	public static final int SNOW = 1, SAND = 2, PAPER = 4, ALL = SNOW | SAND | PAPER;

	public static boolean matches(int mask, BlockState state) {
		if (state.isAir()) {
			return (mask & PAPER) != 0;
		}
		return (mask & (GrainTool.isSnow(state) ? SNOW : SAND)) != 0;
	}

	private static boolean allowed(CommandSourceStack source) {
		var player = source.getPlayer();
		return source.hasPermission(2) || player != null && source.getServer().isSingleplayerOwner(player.getGameProfile());
	}

	@SubscribeEvent
	public static void register(RegisterCommandsEvent event) {
		var clear = Commands.literal("clear").requires(GrainClear::allowed)
				.executes(ctx -> clear(ctx.getSource(), ALL, "all"));
		clear.then(Commands.literal("all").executes(ctx -> clear(ctx.getSource(), ALL, "all")));
		clear.then(Commands.literal("snow").executes(ctx -> clear(ctx.getSource(), SNOW, "snow")));
		clear.then(Commands.literal("sand").executes(ctx -> clear(ctx.getSource(), SAND, "sand")));
		clear.then(Commands.literal("paper").executes(ctx -> clear(ctx.getSource(), PAPER, "paper")));
		event.getDispatcher().register(Commands.literal("yearecho").then(clear));
	}

	private static int clear(CommandSourceStack source, int mask, String name) {
		var level = source.getLevel();
		var ledger = RegionLedger.get(level);
		ledger.clear(mask);
		var packet = new GrainSync(GrainSync.CLEAR, level.dimension().location(), ledger.namespace(),
				mask, 0, level.getGameTime(), GrainSnapshot.EMPTY);
		for (var player : level.players()) {
			PacketDistributor.sendToPlayer(player, packet);
		}
		source.sendSuccess(() -> Component.translatable("grain.yearecho.clear." + name), true);
		return 1;
	}
}
