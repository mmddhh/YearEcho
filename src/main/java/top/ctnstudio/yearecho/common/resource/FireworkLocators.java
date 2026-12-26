package top.ctnstudio.yearecho.common.resource;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;

/**
 * 服务端物理与客户端特效共用的模型局部坐标，单位为格。
 */
public class FireworkLocators {
	private static final JsonObject MODELS = readModels();
	private static final Map<String, List<Vec3>> LAUNCH_PORTS = readLaunchPorts();
	public static final List<Vec3> BURSTS = positions("firecracker_chain", "burst");
	public static final Vec3 CHAIN_SPARK = spark("firecracker_chain");

	private static JsonObject readModels() {
		var stream = FireworkLocators.class.getResourceAsStream("/assets/yearecho/firework_locators.json");
		try (var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		} catch (IOException error) {
			throw new ExceptionInInitializerError(error);
		}
	}

	private static Vec3 point(JsonArray xyz) {
		// GeckoLib 烘焙顶点时会镜像模型的 X 轴。
		return new Vec3(-xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble());
	}

	public static Vec3 spark(String model) {
		return point(MODELS.getAsJsonObject(model).getAsJsonArray("spark"));
	}

	public static Vec3 fuseTip(String model, float remainingRatio) {
		var root = MODELS.getAsJsonObject(model).getAsJsonArray("fuse_root");
		Vec3 end = spark(model);
		return root == null ? end : point(root).lerp(end, Mth.clamp(remainingRatio, 0, 1));
	}

	private static List<Vec3> positions(String model, String group) {
		var positions = new ArrayList<Vec3>();
		for (var xyz : MODELS.getAsJsonObject(model).getAsJsonArray(group)) {
			positions.add(point(xyz.getAsJsonArray()));
		}
		return List.copyOf(positions);
	}

	public static String segment(int index) {
		return "cracker_" + (index < 9 ? "0" : "") + (index + 1);
	}

	private static Map<String, List<Vec3>> readLaunchPorts() {
		var ports = new HashMap<String, List<Vec3>>();
		for (String model : MODELS.keySet()) {
			if (MODELS.getAsJsonObject(model).has("launch")) {
				ports.put(model, positions(model, "launch"));
			}
		}
		return Map.copyOf(ports);
	}

	public static double mouthHeight(String model) {
		return LAUNCH_PORTS.get(model).getFirst().y;
	}

	/** 同一实体的多发礼花共用排列，读档后按原 UUID 重建。 */
	public static List<Vec3> launchOrder(String model, UUID id) {
		List<Vec3> ports = LAUNCH_PORTS.get(model);
		if (ports.size() == 1) return ports;

		var order = new ArrayList<>(ports);
		Collections.shuffle(order, new Random(id.getMostSignificantBits() ^ id.getLeastSignificantBits()));
		return List.copyOf(order);
	}

	public static Vec3 launch(String model, UUID id, int fired) {
		return launch(launchOrder(model, id), fired);
	}

	public static Vec3 launch(List<Vec3> ports, int fired) {
		if (ports.size() == 1) {
			double angle = fired * 2.3999632297;
			return ports.getFirst().add(Math.cos(angle) / 32, 0, Math.sin(angle) / 32);
		}
		return ports.get(fired % ports.size());
	}
}
