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
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;

/**
 * 服务端物理与客户端特效共用的模型局部坐标，单位为格。
 */
public final class FireworkLocators {
	private static final JsonObject MODELS = readModels();
	public static final List<Vec3> BURSTS = positions("firecracker_chain", "burst");
	public static final Vec3 CHAIN_SPARK = spark("firecracker_chain");

	private FireworkLocators() {
	}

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

	public static double mouthHeight(String model) {
		return MODELS.getAsJsonObject(model).getAsJsonArray("launch").get(0).getAsJsonArray().get(1).getAsDouble();
	}

	public static Vec3 launch(String model, UUID id, int fired) {
		var ports = new ArrayList<>(positions(model, "launch"));
		// 固定发射口的排列顺序，确保连发中途读档后仍能选中同一个发射口。
		Collections.shuffle(ports, new Random(id.getMostSignificantBits() ^ id.getLeastSignificantBits()));
		if (ports.size() == 1) {
			double angle = fired * 2.3999632297;
			return ports.get(0).add(Math.cos(angle) / 32, 0, Math.sin(angle) / 32);
		}
		return ports.get(fired % ports.size());
	}
}
