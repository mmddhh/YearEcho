package top.ctnstudio.yearecho.client.granular;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class GrainConfig {
	public static final ModConfigSpec SPEC;
	private static final ModConfigSpec.IntValue DETAIL;
	private static final ModConfigSpec.BooleanValue GPU;
	private static final ModConfigSpec.IntValue BUDGET;
	private static final ModConfigSpec.IntValue RANGE;
	private static final ModConfigSpec.BooleanValue ADAPTIVE;
	private static volatile GrainOptions current = GrainOptions.DEFAULT;

	static {
		var builder = new ModConfigSpec.Builder();
		builder.push("granular");
		DETAIL = builder.defineInRange("detail", GrainOptions.DEFAULT.detail(), 1, 8);
		GPU = builder.define("gpu", GrainOptions.DEFAULT.gpu());
		BUDGET = builder.defineInRange("budget", 0, 0, GrainOptions.MAX_BUDGET);
		RANGE = builder.defineInRange("range", 0, 0, GrainOptions.MAX_RANGE);
		ADAPTIVE = builder.define("adaptive", GrainOptions.DEFAULT.adaptive());
		builder.pop();
		SPEC = builder.build();
	}

	public static void registerListeners(IEventBus modBus) {
		modBus.addListener(ModConfigEvent.Loading.class, GrainConfig::refresh);
		modBus.addListener(ModConfigEvent.Reloading.class, GrainConfig::refresh);
	}

	private static void refresh(ModConfigEvent event) {
		if (event.getConfig().getSpec() != SPEC) {
			return;
		}
		current = new GrainOptions(DETAIL.get(), GPU.get(), BUDGET.get(), RANGE.get(), ADAPTIVE.get());
	}

	public static GrainOptions current() {
		return current;
	}
}
