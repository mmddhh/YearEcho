package top.ctnstudio.yearecho.data;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarFile;

/** 发布前核对实际前置 JAR 的模组标识、版本和主模组的依赖范围。 */
public class ReleaseChecks {
	public static void main(String[] args) throws IOException, InvalidVersionSpecificationException {
		var metadata = new TomlParser().parse(Files.readString(Path.of(args[0])));
		List<UnmodifiableConfig> dependencies = metadata.get("dependencies." + args[1]);
		Map<String, String> expected = Map.of("particlestorm", args[2], "geckolib", args[3]);
		Map<String, String> resolved = new HashMap<>();
		for (int index = 4; index < args.length; index++) {
			var mod = readMod(args[index]);
			String id = mod.get("modId");
			if (resolved.put(id, mod.get("version")) != null) {
				throw new IllegalStateException("Duplicate release mod " + id);
			}
		}

		if (!expected.equals(resolved)) {
			throw new IllegalStateException("Expected " + expected + ", resolved " + resolved);
		}

		for (var mod : resolved.entrySet()) {
			var dependency = dependencies.stream().filter(entry -> mod.getKey().equals(entry.get("modId")))
					.findFirst().orElseThrow(() -> new IllegalStateException("Missing dependency " + mod.getKey()));
			String side = mod.getKey().equals("geckolib") ? "BOTH" : "CLIENT";
			String range = dependency.get("versionRange");
			if (!"required".equals(dependency.get("type")) || !side.equals(dependency.get("side"))
					|| !VersionRange.createFromVersionSpec(range).containsVersion(new DefaultArtifactVersion(mod.getValue()))) {
				throw new IllegalStateException("Incompatible release dependency " + mod + " for " + dependency);
			}
		}
	}

	private static UnmodifiableConfig readMod(String path) throws IOException {
		try (var jar = new JarFile(path);
				var input = jar.getInputStream(jar.getJarEntry("META-INF/neoforge.mods.toml"))) {
			var metadata = new TomlParser().parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
			List<UnmodifiableConfig> mods = metadata.get("mods");
			return mods.getFirst();
		}
	}
}
