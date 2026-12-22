package top.ctnstudio.yearecho.client.decoration;

import net.minecraft.client.renderer.LightTexture;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.YearEcho;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

final class FixtureMesh {
	private static final int[] CORNER_U = {0, 0, 1, 1};
	private static final int[] CORNER_V = {0, 1, 1, 0};
	final ResourceLocation texture;
	private final List<Vertex> vertices = new ArrayList<>();

	FixtureMesh(String name) {
		this(YearEcho.id("textures/block/decoration/" + name + ".png"));
	}

	FixtureMesh(ResourceLocation texture) {
		this.texture = texture;
	}

	static JsonObject geometry(ResourceManager resources, String name) {
		return geometry(resources, YearEcho.id("geo/fixture/" + name + ".geo.json"));
	}

	static JsonObject geometry(ResourceManager resources, ResourceLocation location) {
		return readModel(resources, location).getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
	}

	static JsonObject readModel(ResourceManager resources, ResourceLocation location) {
		try (Reader input = resources.openAsReader(location)) {
			return JsonParser.parseReader(input).getAsJsonObject();
		} catch (IOException failure) {
			throw new IllegalStateException("Missing model: " + location, failure);
		}
	}

	static Vector3f locator(JsonObject geometry, String group, String name) {
		for (var entry : geometry.getAsJsonArray("bones")) {
			var bone = entry.getAsJsonObject();
			if (!group.equals(bone.get("name").getAsString())) {
				continue;
			}
			var locators = bone.getAsJsonObject("locators");
			if (locators != null && locators.has(name)) {
				return vector(locators, name).div(16);
			}
		}
		throw new IllegalArgumentException("Missing locator " + group + "/" + name);
	}

	static Vector3f pivot(JsonObject geometry, String group) {
		for (var entry : geometry.getAsJsonArray("bones")) {
			var bone = entry.getAsJsonObject();
			if (group.equals(bone.get("name").getAsString())) {
				return vector(bone, "pivot").div(16);
			}
		}
		throw new IllegalArgumentException("Missing bone " + group);
	}

	static Vector3f vector(JsonObject cube, String key) {
		if (!cube.has(key)) {
			return new Vector3f();
		}
		JsonArray values = cube.getAsJsonArray(key);
		return new Vector3f(values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat());
	}

	private static float[] uv(JsonElement mapping, Direction direction, Vector3f size) {
		if (mapping.isJsonObject()) {
			var face = mapping.getAsJsonObject().getAsJsonObject(direction.getSerializedName());
			if (face == null) {
				return null;
			}
			var origin = face.getAsJsonArray("uv");
			if (origin.size() == 4) {
				float left = origin.get(0).getAsFloat();
				float top = origin.get(1).getAsFloat();
				return new float[]{left, top, origin.get(2).getAsFloat() - left, origin.get(3).getAsFloat() - top};
			}
			var extent = face.getAsJsonArray("uv_size");
			return new float[]{origin.get(0).getAsFloat(), origin.get(1).getAsFloat(), extent.get(0).getAsFloat(), extent.get(1).getAsFloat()};
		}
		float left = mapping.getAsJsonArray().get(0).getAsFloat();
		float top = mapping.getAsJsonArray().get(1).getAsFloat();
		return switch (direction) {
			case UP -> new float[]{left + size.z, top, size.x, size.z};
			case DOWN -> new float[]{left + size.z + size.x, top + size.z, size.x, -size.z};
			case EAST -> new float[]{left, top + size.z, size.z, size.y};
			case NORTH -> new float[]{left + size.z, top + size.z, size.x, size.y};
			case WEST -> new float[]{left + size.z + size.x, top + size.z, size.z, size.y};
			case SOUTH -> new float[]{left + size.z * 2 + size.x, top + size.z, size.x, size.y};
		};
	}

	void bake(JsonObject geometry, String group, float offsetY) {
		for (JsonElement entry : geometry.getAsJsonArray("bones")) {
			JsonObject bone = entry.getAsJsonObject();
			if (!bone.has("cubes") || !group.equals(bone.get("name").getAsString())) {
				continue;
			}
			bakeBone(geometry, bone, new Matrix4f().translation(0, offsetY / 16, 0));
		}
	}

	void bakeBone(JsonObject geometry, JsonObject bone, Matrix4f transform) {
		var description = geometry.getAsJsonObject("description");
		float width = description.get("texture_width").getAsFloat();
		float height = description.get("texture_height").getAsFloat();
		String group = bone.get("name").getAsString();
		boolean sideStick = group.equals("xiang1") || group.equals("xiang2");
		for (JsonElement cube : bone.getAsJsonArray("cubes")) {
			bakeCube(cube.getAsJsonObject(), width, height, transform, sideStick);
		}
	}

	private void bakeCube(JsonObject cube, float width, float height, Matrix4f transform, boolean sideStick) {
		Vector3f size = vector(cube, "size");
		Vector3f center = vector(cube, "origin").fma(0.5F, size);
		Vector3f pivot = vector(cube, "pivot");
		Vector3f angles = vector(cube, "rotation").mul((float) Math.PI / 180);
		Quaternionf rotation = new Quaternionf().rotationZYX(sideStick ? -angles.z : angles.z, angles.y, angles.x);
		float inflate = cube.has("inflate") ? cube.get("inflate").getAsFloat() : 0;
		bakeBox(cube.get("uv"), size, center, pivot, rotation, width, height, transform, inflate);
	}

	private void bakeBox(JsonElement mapping, Vector3f size, Vector3f center, Vector3f pivot, Quaternionf rotation,
	                     float width, float height, Matrix4f transform, float inflate) {
		Vector3f half = new Vector3f(size).mul(0.5F).add(inflate, inflate, inflate);
		for (Direction face : Direction.values()) {
			float[] uv = uv(mapping, face, size);
			if (uv == null || uv[2] == 0 || uv[3] == 0) {
				continue;
			}
			Vector3f normal = new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ());
			Vector3f up = face.getAxis().isVertical() ? new Vector3f(0, 0, -face.getStepY()) : new Vector3f(0, 1, 0);
			Vector3f right = new Vector3f(up).cross(normal);
			Vector3f transformed = rotation.transform(new Vector3f(normal));
			transform.transformDirection(transformed).normalize();
			for (int corner = 0; corner < 4; corner++) {
				int column = CORNER_U[corner];
				int row = CORNER_V[corner];
				Vector3f point = new Vector3f(normal).fma(column * 2 - 1, right).fma(1 - row * 2, up)
						.mul(half).add(center).sub(pivot).rotate(rotation).add(pivot).div(16);
				transform.transformPosition(point);
				vertices.add(new Vertex(point, transformed, (uv[0] + column * uv[2]) / width, (uv[1] + row * uv[3]) / height));
			}
		}
	}

	void glow(PoseStack.Pose pose, MultiBufferSource buffers, PyroVisuals.Frame frame) {
		draw(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(texture)), LightTexture.FULL_BRIGHT, frame.color());
	}

	void draw(PoseStack poses, MultiBufferSource buffers, int light) {
		draw(poses, buffers, light, -1);
	}

	void draw(PoseStack poses, MultiBufferSource buffers, int light, int color) {
		var type = color == -1 ? RenderType.entityCutoutNoCull(texture) : RenderType.entityTranslucent(texture);
		draw(poses.last(), buffers.getBuffer(type), light, color);
	}

	void draw(PoseStack.Pose pose, VertexConsumer output, int light, int color) {
		for (Vertex vertex : vertices) {
			var point = vertex.point;
			var normal = vertex.normal;
			output.addVertex(pose, point.x, point.y, point.z).setColor(color).setUv(vertex.horizontal, vertex.vertical)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, normal.x, normal.y, normal.z);
		}
	}

	private record Vertex(Vector3f point, Vector3f normal, float horizontal, float vertical) {
	}
}
