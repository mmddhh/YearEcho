package top.ctnstudio.yearecho.events.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.world.block.firecracker.FuseWireBlock;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;
import top.ctnstudio.yearecho.world.item.festival.RedEnvelopeItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firework.RocketChairItem;

import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

class OperationHints {
	private static final String PREFIX = "tooltip.yearecho.controls.";
	private static final Component USE = Component.keybind("key.use").withStyle(ChatFormatting.YELLOW);
	private static final Component SNEAK = Component.keybind("key.sneak").withStyle(ChatFormatting.YELLOW);
	private static final Component ATTACK = Component.keybind("key.attack").withStyle(ChatFormatting.YELLOW);
	private static final Component JUMP = Component.keybind("key.jump").withStyle(ChatFormatting.YELLOW);
	private static final Map<Item, List<String>> HINTS = Map.ofEntries(
			Map.entry(Items.BUCKET, List.of("bucket")),
			Map.entry(Items.FIREWORK_ROCKET, List.of("rocket", "upright")),
			Map.entry(YearEchoItems.IRON_BASIN.get(), List.of("basin", "upright")),
			Map.entry(YearEchoItems.DUSTPAN.get(), List.of("pan", "pan_use")),
			Map.entry(YearEchoItems.BROOM.get(), List.of("broom", "radius")),
			Map.entry(YearEchoItems.GRAIN_SHOVEL.get(), List.of("sample", "shovel", "amount")),
			Map.entry(YearEchoItems.FIREWORK_RACK.get(), List.of("rack", "aim", "power")),
			Map.entry(YearEchoItems.FIREWORK_WORKBENCH.get(), List.of("bench")),
			Map.entry(YearEchoItems.FIRECRACKER_NORMAL.get(), List.of("throw", "place", "upright")),
			Map.entry(YearEchoItems.FIRECRACKER_LARGE.get(), List.of("throw", "place", "upright")),
			Map.entry(YearEchoItems.FIRECRACKER_MATCH.get(), List.of("match", "match_ground")),
			Map.entry(YearEchoItems.FIRECRACKER_CHAIN.get(), List.of("chain", "upright")),
			Map.entry(YearEchoItems.FIRECRACKER_TWO_STAGE.get(), List.of("stage", "upright")),
			Map.entry(YearEchoItems.FIRECRACKER_SNAP.get(), List.of("snap")),
			Map.entry(YearEchoItems.SKY_MONKEY.get(), List.of("sky")),
			Map.entry(YearEchoItems.FIREWORK_SPARKLER.get(), List.of("ignite")),
			Map.entry(YearEchoItems.INCENSE_BURNER.get(), List.of("burner")),
			Map.entry(YearEchoItems.LIGHTER.get(), List.of("lighter")),
			Map.entry(YearEchoItems.WRITING_BRUSH.get(), List.of("brush")),
			Map.entry(YearEchoItems.LUCKY_MONEY.get(), List.of("open")),
			Map.entry(YearEchoItems.LANTERN_RIDDLE.get(), List.of("riddle")),
			Map.entry(YearEchoItems.KITCHEN_GOD_CANDY.get(), List.of("offer")));

	static void append(ItemStack stack, List<Component> lines, boolean lit, BooleanSupplier details) {
		if (lit) {
			String hint = FirecrackerItem.isThrowable(stack) ? "burning" : "lit";
			lines.add(Component.translatable(PREFIX + hint, USE).withStyle(ChatFormatting.GOLD));
			return;
		}
		if (stack.getItem() instanceof RocketChairItem || stack.is(YearEchoItems.BIG_RED_FIRECRACKER.get())) {
			expanded(stack, lines, details.getAsBoolean());
			return;
		}
		if (ShowItems.count(stack) > 1) {
			tube(stack, lines);
			return;
		}

		for (String hint : HINTS.getOrDefault(stack.getItem(), List.of())) {
			line(lines, hint);
		}
		contextual(stack, lines);
	}

	private static void contextual(ItemStack stack, List<Component> lines) {
		if (stack.getItem() instanceof PaperItem) {
			line(lines, "paper");
		}
		if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FuseWireBlock) {
			line(lines, "wire");
		}
		if (stack.is(YearEchoItems.RED_ENVELOPE.get())) {
			line(lines, RedEnvelopeItem.sealed(stack) ? "open" : "envelope");
		}
		if (stack.is(YearEchoItems.INCENSE.get())) {
			line(lines, IncenseItem.isLit(stack) ? "incense" : "ignite");
		}
	}

	private static void tube(ItemStack stack, List<Component> lines) {
		if (ShowItems.isSpentTube(stack)) {
			return;
		}

		int capacity = ShowItems.count(stack);
		lines.add(Component.translatable(PREFIX + "shots", capacity - ShowItems.progress(stack), capacity)
				.withStyle(ChatFormatting.GRAY));
		if (stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get())) {
			line(lines, "light_place");
		}
		line(lines, "upright");
	}

	private static void expanded(ItemStack stack, List<Component> lines, boolean show) {
		if (!show) {
			lines.add(Component.translatable(PREFIX + "more", Component.literal("Shift").withStyle(ChatFormatting.YELLOW))
					.withStyle(ChatFormatting.DARK_GRAY));
			return;
		}

		if (stack.getItem() instanceof RocketChairItem) {
			line(lines, "fuel");
			line(lines, "ride");
			line(lines, "exit");
			lines.add(Component.translatable(PREFIX + "heat").withStyle(ChatFormatting.GOLD));
		} else {
			line(lines, "pull");
			line(lines, "split");
			line(lines, "pin");
		}
	}

	private static void line(List<Component> lines, String hint) {
		lines.add(Component.translatable(PREFIX + hint, USE, SNEAK, ATTACK, JUMP).withStyle(ChatFormatting.GRAY));
	}
}
