package top.ctnstudio.yearecho.client.decoration;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import top.ctnstudio.yearecho.YearEcho;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

public final class PyroVisuals {
	private static Map<String, Settings> profiles;
	private static int generation;
	public static final Frame OFF = new Frame(0, 0, 0, 0, 0, 0);

	public static void reload(ResourceManager resources) {
		try (var reader = resources.openAsReader(YearEcho.id("pyro_visuals.json"))) {
			load(JsonParser.parseReader(reader).getAsJsonObject());
		} catch (IOException error) {
			throw new UncheckedIOException(error);
		}
	}

	static void load(JsonObject json) {
		var defaults = json.getAsJsonObject("default");
		var next = new HashMap<String, Settings>();
		next.put("default", new Settings(defaults));
		json.getAsJsonObject("overrides").entrySet().forEach(entry -> {
			var merged = defaults.deepCopy();
			entry.getValue().getAsJsonObject().entrySet().forEach(field -> merged.add(field.getKey(), field.getValue()));
			next.put(entry.getKey(), new Settings(merged));
		});
		profiles = Map.copyOf(next);
		generation++;
	}

	public static int generation() {
		return generation;
	}

	private static Settings settings(String key) {
		return profiles.getOrDefault(key, profiles.get("default"));
	}

	static float handRecoil(float age) {
		var p = settings("firework_tube_long");
		return age >= p.recoil ? 0 : (float) (Math.exp(-p.decay * age) * Math.cos(age * p.handSpeed));
	}

	public static float recoil(String key, float age) {
		return Mth.clamp(1 - age / settings(key).recoil, 0, 1);
	}

	public static float urgency(String key, float remaining) {
		return remaining <= 0 ? 0 : Math.max(0, 1 - remaining / settings(key).window);
	}

	public static Frame evaluate(String key, float remaining, double time) {
		if (remaining <= 0) return OFF;
		var profile = settings(key);
		float urgency = urgency(key, remaining);
		var phase = remaining <= profile.window ? profile.flash : profile.breath;
		float pulse = (float) (0.5 + 0.5 * Math.sin(time * phase.speed));
		float intensity = Mth.lerp(pulse, phase.min, phase.max);
		float motion = Mth.lerp(urgency, profile.idle, 1);
		double angle = time * profile.speed;
		return new Frame(profile.pos * motion * (float) Math.sin(angle), profile.rot * motion * (float) Math.cos(angle),
				profile.swell * motion * pulse, intensity, profile.breath.rgb(profile.flash, urgency, 1),
				profile.breath.rgb(profile.flash, urgency, intensity));
	}

	public record Frame(float jitterPos, float jitterRot, float swell, float intensity, int rgb, int additive) {
		public int color() {
			return Math.round(intensity * 255) << 24 | rgb;
		}

		public void apply(PoseStack poses) {
			poses.translate(jitterPos, 0, 0);
			poses.mulPose(Axis.ZP.rotationDegrees(jitterRot));
			poses.scale(1 + swell, 1 + swell, 1 + swell);
		}
	}

	private record Settings(float window, float recoil, Phase breath, Phase flash, float pos, float rot,
	                        float swell, float speed, float idle, float decay, float handSpeed) {
		Settings(JsonObject data) {
			this(number(data, "urgent_window_ticks"), number(data, "recoil_ticks"), new Phase(data, "breath"),
					new Phase(data, "urgent"), number(data, "mesh_jitter_pos"), number(data, "mesh_jitter_rot"),
					number(data, "mesh_swell"), number(data, "mesh_jitter_speed"), number(data, "mesh_breath_motion"),
					number(data, "hand_recoil_decay"), number(data, "hand_recoil_speed"));
			if (window == 0 || recoil == 0 || idle > 1) throw new IllegalArgumentException("Invalid pyro timing or motion");
		}
	}

	private static float number(JsonObject data, String key) {
		float value = data.get(key).getAsFloat();
		if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException(key);
		return value;
	}

	private record Phase(float speed, float min, float max, float[] color) {
		Phase(JsonObject data, String key) {
			this(number(data, key.equals("breath") ? "breath_speed" : "urgent_flash_speed"),
					number(data, key + "_min_intensity"), number(data, key + "_max_intensity"), new float[3]);
			var channels = data.getAsJsonArray(key + "_color");
			if (min > max || max > 1 || channels.size() != 3) throw new IllegalArgumentException(key);
			for (int i = 0; i < 3; i++) {
				color[i] = channels.get(i).getAsFloat();
				if (!(color[i] >= 0 && color[i] <= 1)) throw new IllegalArgumentException(key + "_color");
			}
		}

		int rgb(Phase to, float urgency, float strength) {
			int rgb = 0;
			for (int i = 0; i < 3; i++) {
				rgb = rgb << 8 | Math.round(255 * strength * Mth.lerp(urgency, color[i], to.color[i]));
			}
			return rgb;
		}
	}
}
