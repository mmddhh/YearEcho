package top.ctnstudio.yearecho.client.granular;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModInfo;
import top.ctnstudio.yearecho.YearEcho;
import java.lang.reflect.Proxy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GrainConfigChecks {
	public static void main(String[] args) throws IOException {
		var defaults = GrainOptions.DEFAULT;
		if (defaults.limit() != 16384 || defaults.distance() != 32 || !defaults.enabled() || !defaults.adaptive()) {
			throw new AssertionError("Wrong defaults");
		}
		for (int detail = 1; detail <= 8; detail++) {
			var options = new GrainOptions(detail, true, 0, 0, true);
			if (options.enabled() != (detail > 1) || options.distance() != 8 * detail
					|| options.limit() != 4096 * detail) {
				throw new AssertionError("Preset " + detail);
			}
		}
		var fixture = Files.createDirectories(Path.of("tmp", "grain-options").toAbsolutePath());
		FMLPaths.loadAbsolutePaths(fixture);
		var directory = Files.createTempDirectory(fixture, "settings-");
		var path = directory.resolve("test.toml");
		var info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[]{IModInfo.class},
				(proxy, method, arguments) -> YearEcho.MOD_ID);
		var bus = BusBuilder.builder().build();
		GrainConfig.registerListeners(bus);
		var container = new ModContainer(info) {
			@Override
			public IEventBus getEventBus() { return bus; }
		};
		var tracker = new ConfigTracker();
		tracker.registerConfig(ModConfig.Type.CLIENT, GrainConfig.SPEC, container, path.getFileName().toString());
		try {
			try (var existing = CommentedFileConfig.builder(path).sync().build()) {
				GrainConfig.SPEC.correct(existing);
				existing.set("granular.detail", 3);
				existing.save();
			}
			tracker.loadConfigs(ModConfig.Type.CLIENT, directory, directory);
			if (GrainConfig.current().detail() != 3) {
				throw new AssertionError("Existing settings were not loaded");
			}

			var custom = new GrainOptions(7, false, 262144, 48, false);
			save(custom);
			if (GrainConfig.current().enabled() || GrainConfig.current().distance() != 48) {
				throw new AssertionError("Not applied");
			}

			try (var disk = CommentedFileConfig.builder(path).sync().build()) {
				disk.load();
				if (!GrainConfig.SPEC.isCorrect(disk) || disk.getInt("granular.detail") != 7
						|| disk.getInt("granular.range") != 48 || disk.getInt("granular.budget") != 262144
						|| !Boolean.FALSE.equals(disk.get("granular.gpu")) || !Boolean.FALSE.equals(disk.get("granular.adaptive"))) {
					throw new AssertionError("Saved file did not match");
				}
				save(defaults);
				if (GrainConfig.current().detail() != defaults.detail() || !GrainConfig.current().enabled()) {
					throw new AssertionError("Reset was not applied");
				}
				disk.load();
				if (disk.getInt("granular.detail") != 4 || disk.getInt("granular.range") != 0 || disk.getInt("granular.budget") != 0
						|| !Boolean.TRUE.equals(disk.get("granular.gpu")) || !Boolean.TRUE.equals(disk.get("granular.adaptive"))) {
					throw new AssertionError("Reset did not persist");
				}
			}
		} finally {
			tracker.unloadConfigs(ModConfig.Type.CLIENT);
			Files.deleteIfExists(path);
			Files.deleteIfExists(directory);
		}
		System.out.println("Grain settings: 8 presets, live apply, TOML readback and reset passed");
	}
	private static void save(GrainOptions options) {
		var values = GrainConfig.SPEC.getValues();
		values.<ModConfigSpec.IntValue>get("granular.detail").set(options.detail());
		values.<ModConfigSpec.BooleanValue>get("granular.gpu").set(options.gpu());
		values.<ModConfigSpec.IntValue>get("granular.budget").set(options.budget());
		values.<ModConfigSpec.IntValue>get("granular.range").set(options.range());
		values.<ModConfigSpec.BooleanValue>get("granular.adaptive").set(options.adaptive());
		GrainConfig.SPEC.save();
	}
}