package top.ctnstudio.yearecho.client.decoration;

import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.client.effect.CrossfadeLoopSound;
import top.ctnstudio.yearecho.client.gui.hud.BasinOverlay;
import top.ctnstudio.yearecho.world.entity.firework.ChainBodyPhysics;
import top.ctnstudio.yearecho.world.entity.firework.ChainSwing;
import top.ctnstudio.yearecho.common.resource.FireworkLocators;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

import javax.imageio.ImageIO;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FixtureChecks {
	private static final String ROOT = "/assets/" + YearEcho.MOD_ID + "/";

	private static void checkLocators() {
		if (FireworkLocators.BURSTS.size() != 24 || FireworkLocators.BURSTS.stream().distinct().count() != 24) {
			throw new AssertionError("Expected 24 distinct chain bursts");
		}
		var id = new UUID(42, 121);
		for (String tube : List.of("normal", "large", "long")) {
			String model = "firework_tube_" + tube;
			int ports = switch (tube) {
				case "normal" -> 5;
				case "large" -> 9;
				default -> 6;
			};
			var order = FireworkLocators.launchOrder(model, id);
			var restored = FireworkLocators.launchOrder(model, id);
			var used = new HashSet<Vec3>();
			for (int shot = 0; shot < ports; shot++) {
				var point = FireworkLocators.launch(order, shot);
				if (!point.equals(FireworkLocators.launch(restored, shot))) {
					throw new AssertionError("Launch order changed on reload for " + model);
				}
				if (!used.add(point) || point.equals(FireworkLocators.spark(model))) {
					throw new AssertionError("Invalid launch point for " + model);
				}
			}
		}
	}
	public static void run() throws IOException {
		checkLocators();
		checkPyro();
		var redGeometry = read("geo/entity/firecracker/big_red_section.geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
		var red = new BigRedModel(redGeometry);
		for (var direction : List.of(new Vec3(1, 0, 0), new Vec3(0, 0, 1), new Vec3(2, 3, 4))) {
			var pose = new PoseStack();
			red.orient(pose, direction.x, direction.y, direction.z, PyroVisuals.OFF);
			var axis = pose.last().pose().transformDirection(new Vector3f(0, 1, 0));
			if (Math.abs(axis.y) > 1E-5 || Math.abs(axis.dot(direction.toVector3f())) > 1E-5) {
				throw new AssertionError("Big Red body does not lie across the cord");
			}
		}
		checkHeadwear();
		checkSounds();
		checkSparkler();
		for (var camera : CameraType.values()) {
			boolean first = camera == CameraType.FIRST_PERSON;
			if (!HeldEffects.matchesView(camera, true, first) || HeldEffects.matchesView(camera, true, !first)
					|| HeldEffects.matchesView(camera, false, true) || !HeldEffects.matchesView(camera, false, false)) {
				throw new AssertionError("Hand particle pass mismatch: " + camera);
			}
		}
		for (String block : List.of("fu", "diamond_painting")) {
			var variants = read("blockstates/" + block).getAsJsonObject("variants");
			for (int turn = 0; turn < 4; turn++) {
				var up = variants.getAsJsonObject("special=false,facing=up,turn=" + turn);
				var down = variants.getAsJsonObject("special=false,facing=down,turn=" + turn);
				if (up.get("x").getAsInt() != 90 || down.get("x").getAsInt() != 270) {
					throw new AssertionError("Inverted horizontal face: " + block);
				}
			}
		}
		for (String name : List.of("red_lantern", "festival_lantern", "incense_burner")) {
			var geometry = read("geo/fixture/" + name + ".geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
			for (var element : geometry.getAsJsonArray("bones")) {
				var bone = element.getAsJsonObject();
				if (!bone.has("cubes")) {
					continue;
				}

				String group = bone.get("name").getAsString();
				String texture = group.matches("xiang[012]?") ? "incense" : name.equals("red_lantern") ? "lantern_round" : name;
				if (FixtureChecks.class.getResource(ROOT + "textures/block/decoration/" + texture + ".png") == null) {
					throw new AssertionError("Missing fixture texture: " + texture);
				}
				new FixtureMesh(texture).bake(geometry, group, 0);
			}
		}
		checkFirecrackers();
		checkHeldChain();
		checkBrush();
		var flat = read("models/item/gui/common/flat");
		var planes = flat.getAsJsonArray("elements");
		if (!flat.get("gui_light").getAsString().equals("front") || planes.size() != 1) {
			throw new AssertionError("Expected one front-lit GUI plane");
		}
		var plane = planes.get(0).getAsJsonObject();
		if (!plane.getAsJsonArray("from").get(2).equals(plane.getAsJsonArray("to").get(2))
				|| !plane.getAsJsonObject("faces").getAsJsonObject("south").get("texture").getAsString().equals("#layer0")) {
			throw new AssertionError("GUI plane must use the item sprite");
		}
		for (String name : List.of("incense", "firework_sparkler", "firework_sparkler_lit")) {
			String model = YearEcho.MOD_ID + ":item/gui/" + ModGeoResources.path(name);
			var definition = read("models/item/" + name);
			var gui = definition.getAsJsonObject("perspectives").getAsJsonObject("gui");
			if (!gui.get("parent").getAsString().equals(model) || !definition.has("base")
					|| !definition.get("gui_light").getAsString().equals("front")) {
				throw new AssertionError("Missing GUI transform: " + name);
			}
			var icon = read("models/item/gui/" + ModGeoResources.path(name));
			if (!icon.get("parent").getAsString().equals(YearEcho.MOD_ID + ":item/gui/common/flat")
					|| !icon.getAsJsonObject("textures").get("layer0").getAsString().equals(YearEcho.MOD_ID + ":item/" + ModGeoResources.path(name))) {
				throw new AssertionError("Expected an independent GUI sprite: " + name);
			}
		}
		for (String name : List.of("incense", "firecracker_large", "firework_sparkler", "firework_sparkler_lit")) {
			try (var input = FixtureChecks.class.getResourceAsStream(ROOT + "textures/item/" + ModGeoResources.path(name) + ".png")) {
				if (input == null) {
					throw new AssertionError("Missing item texture: " + name);
				}

				var image = ImageIO.read(input);
				if (image == null || image.getWidth() != 16 || image.getHeight() != 16 || !image.getColorModel().hasAlpha()) {
					throw new AssertionError("Expected 16x16 transparent icon: " + name);
				}
			}
		}
		if (FixtureChecks.class.getResource(ROOT + "blockstates/lighter.json") != null) {
			throw new AssertionError("Removed lighter block still present");
		}
	}
	private static void checkPyro() throws IOException {
		var data = read("pyro_visuals");
		PyroVisuals.load(data);
		var tracks = read("animations/firework/common_pyro.animation").getAsJsonObject("animations");
		var baked = KeyFramesAdapter.GEO_GSON.fromJson(tracks, BakedAnimations.class);
		for (String name : List.of("burn", "recoil")) {
			if (baked.getAnimation("animation.yearecho.pyro." + name) == null) throw new AssertionError("GeckoLib failed to bake " + name);
			var track = tracks.getAsJsonObject("animation.yearecho.pyro." + name);
			if (track.get("animation_length").getAsFloat() <= 0 || !track.has("bones")) throw new AssertionError(name);
		}
		for (String query : List.of("ignited", "fuse_progress", "urgency", "recoil")) {
			if (!tracks.toString().contains("query.yearecho_" + query)) throw new AssertionError(query);
		}
		for (String key : data.getAsJsonObject("overrides").keySet()) {
			float early = 0, peak = 0;
			for (int t = 0; t < 200; t++) {
				early = Math.max(early, PyroVisuals.evaluate(key, 20, t).intensity());
				peak = Math.max(peak, PyroVisuals.evaluate(key, 1, t).intensity());
			}
			if (PyroVisuals.evaluate(key, 0, 1).intensity() != 0 || early <= 0 || early >= peak || peak > 1) {
				throw new AssertionError("Invalid pyro brightness for " + key);
			}
		}
		String key = "firecracker_two_stage";
		if (PyroVisuals.urgency(key, 11) <= 0) throw new AssertionError("Missing override");
		data.getAsJsonObject("overrides").remove(key);
		PyroVisuals.load(data);
		if (PyroVisuals.urgency(key, 11) != 0) throw new AssertionError("Stale override");
		PyroVisuals.load(read("pyro_visuals"));
	}

	private static void checkFirecrackers() throws IOException {
		for (String name : List.of("firecracker_normal", "firecracker_large", "firework_rocket",
				"firework_tube_normal", "firework_tube_large")) {
			checkFuse(name);
		}
		var tube = read("geo/entity/firework/tube/long.geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
		var mouth = FixtureMesh.locator(tube, "launch_points", "launch_01");
		if (mouth.distance(FixtureMesh.locator(tube, "fuse", "spark")) > 1.0E-5F
				|| mouth.distance(FireworkLocators.spark("firework_tube_long").toVector3f()) > 1.0E-5F) {
			throw new AssertionError("Held long tube spark must share its launch point");
		}
		var large = read("models/item/firecracker_large");
		if (!large.get("parent").getAsString().equals("minecraft:item/generated")
				|| !large.getAsJsonObject("textures").get("layer0").getAsString().equals(YearEcho.MOD_ID + ":item/firecracker/large")) {
			throw new AssertionError("Large firecracker must use its flat item sprite");
		}
		var model = read("geo/entity/firecracker/normal.geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
		var description = model.getAsJsonObject("description");
		double width = YearEchoEntityTypes.FIRECRACKER_WIDTH;
		boolean foundBody = false;
		var body = model.getAsJsonArray("bones").asList().stream().map(bone -> bone.getAsJsonObject())
				.filter(bone -> bone.get("name").getAsString().equals("body")).findFirst().orElseThrow();
		for (var element : body.getAsJsonArray("cubes")) {
			var cube = element.getAsJsonObject();
			var origin = cube.getAsJsonArray("origin");
			var size = cube.getAsJsonArray("size");
			foundBody |= origin.get(0).getAsDouble() == -width / 2 && origin.get(1).getAsDouble() == 0
					&& origin.get(2).getAsDouble() == -width / 2 && size.get(0).getAsDouble() == width
					&& size.get(1).getAsDouble() == YearEchoEntityTypes.FIRECRACKER_HEIGHT && size.get(2).getAsDouble() == width;
		}
		if (!foundBody) {
			throw new AssertionError("Shared firecracker body does not match its collision bounds");
		}

		for (String name : List.of("firecracker/normal", "firecracker/match")) {
			try (var input = FixtureChecks.class.getResourceAsStream(ROOT + "textures/entity/" + name + ".png")) {
				var image = input == null ? null : ImageIO.read(input);
				if (image == null || image.getWidth() != description.get("texture_width").getAsInt()
						|| image.getHeight() != description.get("texture_height").getAsInt()) {
					throw new AssertionError("Missing or incompatible firecracker texture: " + name);
				}
			}
		}
	}
	private static void checkFuse(String name) throws IOException {
		var geometry = read("geo/entity/" + ModGeoResources.path(name) + ".geo")
				.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
		var fuse = geometry.getAsJsonArray("bones").asList().stream().map(entry -> entry.getAsJsonObject())
				.filter(bone -> bone.get("name").getAsString().equals("fuse")).findFirst().orElseThrow();
		var root = FixtureMesh.pivot(geometry, "fuse");
		var tip = FixtureMesh.locator(geometry, "fuse", "spark");
		boolean vertical = name.startsWith("firecracker_");
		if (!fuse.get("parent").getAsString().equals("body") || fuse.getAsJsonArray("cubes").size() != (vertical ? 2 : 1)
				|| root.distance(FixtureMesh.locator(geometry, "fuse", "fuse_root")) > 1E-5F || root.distance(tip) < 1E-5F) {
			throw new AssertionError("Missing independent fuse or endpoints: " + name);
		}
		for (var element : fuse.getAsJsonArray("cubes")) {
			var cube = element.getAsJsonObject();
			var size = FixtureMesh.vector(cube, "size").div(16);
			var center = FixtureMesh.vector(cube, "origin").div(16).fma(0.5F, size);
			var half = vertical ? new Vector3f(0, size.y / 2, 0) : new Vector3f(-size.x / 2, 0, 0);
			if ((!vertical && cube.has("rotation")) || new Vector3f(center).sub(half).distance(root) > 1E-5F
					|| center.add(half).distance(tip) > 1E-5F) {
				throw new AssertionError("Fuse geometry does not follow its local axis: " + name);
			}
		}
		float angle = (float) Math.toRadians(FixtureMesh.vector(fuse, "rotation").z);
		for (float ratio : new float[]{0, 0.5F, 1}) {
			var point = new Vector3f(tip).sub(root).mul(ratio).rotateZ(-angle).add(root).mul(-1, 1, 1);
			if (point.distance(FireworkLocators.fuseTip(name, ratio).toVector3f()) > 1E-5F) {
				throw new AssertionError("Exported fuse tip mismatch: " + name);
			}
		}
	}

	private static void checkHeldChain() throws IOException {
		var geometry = read("geo/entity/firecracker/chain.geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
		var model = new HeldChainModel(geometry);
		var origin = new Vec3(10000, 12, -10000);
		var down = new Vec3(0, -1, 0);
		var world = new ChainBodyPhysics(origin, down);
		world.recoil(5, 121);
		world.advance(origin, down, true, List.of());
		var bent = new ChainVertices();
		model.drawWorld(new PoseStack(), bent, 0, world, origin, 0.5F, 0, PyroVisuals.OFF, null);
		for (int i = 0; i < FireworkLocators.BURSTS.size(); i++) {
			var cap = world.locator(5 - i / 4, FireworkLocators.BURSTS.get(i), 0.5F);
			if (!bent.hasFaceAt(cap.subtract(origin).toVector3f())) {
				throw new AssertionError("World burst missed its cracker cap: " + i);
			}
		}
		if (!bent.hasFaceAt(world.locator(5, FireworkLocators.CHAIN_SPARK, 0.5F).subtract(origin).toVector3f())) {
			throw new AssertionError("World spark missed the fuse");
		}
		var swing = new ChainSwing(6);
		swing.follow(Vec3.ZERO, 0);
		var poses = new PoseStack();
		var rest = new ChainVertices();
		var tip = model.draw(poses, rest, 0, swing, 0, PyroVisuals.OFF, null);
		if (!poses.clear() || rest.centres.size() != (24 * 3 + 6) * 6
				|| tip.distance(FireworkLocators.CHAIN_SPARK.toVector3f().sub(0, 1, 0)) > 1.0E-5F) {
			throw new AssertionError("Incomplete held chain or misplaced fuse");
		}
		for (var burst : FireworkLocators.BURSTS) {
			if (!rest.hasFaceAt(burst.toVector3f().sub(0, 1, 0))) {
				throw new AssertionError("Missing rotated cracker cap at " + burst);
			}
		}
		var partial = new ChainVertices();
		var next = model.draw(poses, partial, 0, swing, 5, PyroVisuals.OFF, null);
		if (partial.centres.size() != (19 * 3 + 6) * 6 || !partial.hasFaceAt(next)) {
			throw new AssertionError("Spent crackers or incorrect moving fuse");
		}
		swing.follow(new Vec3(0.24, 0, 0), 1);
		var top = swing.link(0, new Vector3f());
		if (top.x >= 0 || top.distance(swing.link(5, new Vector3f())) < 0.01F) {
			throw new AssertionError("Chain did not flex behind the moving hand");
		}
		for (int i = 0; i < 6; i++) {
			if (Math.abs(swing.link(i, new Vector3f()).length() - 1.0F / 6) > 1.0E-5F) {
				throw new AssertionError("Held chain stretched at link " + i);
			}
		}
		poses.mulPose(new Quaternionf().rotationYXZ(1.7F, -0.8F, 0));
		poses.scale(0.4F, 0.4F, 0.4F);
		var moving = new ChainVertices();
		var movingTip = model.draw(poses, moving, 0, swing, 0, PyroVisuals.OFF, null);
		if (!moving.hasFaceAt(movingTip)) {
			throw new AssertionError("Held spark left the moving cracker cap");
		}
		swing.follow(new Vec3(100, 20, 0), 2);
		if (swing.link(0, top).distance(0, -1.0F / 6, 0) > 1.0E-5F) {
			throw new AssertionError("Held chain retained momentum across a teleport");
		}
	}

	private static void checkBrush() throws IOException {
		var item = read("models/item/writing_brush");
		var tool = read("models/item/tool/writing_brush_handheld");
		var display = tool.getAsJsonObject("display");
		if (!item.get("parent").getAsString().equals(YearEcho.MOD_ID + ":item/tool/writing_brush_handheld")
				|| !tool.get("parent").getAsString().equals("minecraft:item/handheld") || display.has("gui")) {
			throw new AssertionError("Brush must use tool transforms only in hand");
		}
		for (String hand : List.of("righthand", "lefthand")) {
			int sign = hand.equals("righthand") ? 1 : -1;
			if (display.getAsJsonObject("firstperson_" + hand).getAsJsonArray("rotation").get(2).getAsInt() != sign * -65
					|| display.getAsJsonObject("thirdperson_" + hand).getAsJsonArray("rotation").get(2).getAsInt() != sign * -35) {
				throw new AssertionError("Incorrect quarter turn for brush: " + hand);
			}
		}
	}
	private static void checkSparkler() throws IOException {
		var camera = new Quaternionf().rotationYXZ(1.7F, -0.8F, 0);
		var lighter = read("geo/fixture/lighter.geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
		var grip = FixtureMesh.locator(lighter, "body", "grip");
		var flame = FixtureMesh.locator(lighter, "body", "flame");
		var pivot = FixtureMesh.pivot(lighter, "lid");
		if (grip.distance(0, 2F / 16, 0) > 1E-5F || flame.distance(0.45F / 16, 5.01F / 16, 0) > 1E-5F
				|| pivot.distance(-2F / 16, 4F / 16, 0) > 1E-5F) {
			throw new AssertionError("Lighter grip, flame or hinge mismatch");
		}
		for (String name : List.of("incense", "firework_sparkler", "firework_sparkler_lit")) {
			boolean incense = name.equals("incense");
			var model = read("geo/fixture/held_" + (incense ? "incense" : "sparkler") + ".geo");
			var rod = new SparklerModel(model.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject(), name);
			var parts = read("models/item/" + ModGeoResources.path(name)).getAsJsonArray("elements");
			var part = parts.get(incense ? 0 : 1).getAsJsonObject();
			float base = (part.getAsJsonArray("from").get(1).getAsFloat() - 8) / 16;
			float top = (part.getAsJsonArray("to").get(1).getAsFloat() - 8) / 16;
			float radius = (part.getAsJsonArray("to").get(0).getAsFloat() - 8) / 16;
			for (int ticks = incense ? 300 : 1; ticks <= 300; ticks++) {
				var poses = new PoseStack();
				poses.mulPose(camera);
				if (!incense) {
					rod.shorten(poses, ticks);
				}

				var matrix = poses.last().pose();
				var joint = matrix.transformPosition(new Vector3f(radius, base, radius));
				var end = matrix.transformPosition(new Vector3f(radius, top, radius));
				var tip = rod.locate(poses);
				var expectedTip = camera.transform(new Vector3f(0, base + (top - base) * ticks / 300, 0));
				if (joint.distance(camera.transform(new Vector3f(radius, base, radius))) > 0.00001F
						|| tip.distance(expectedTip) > 0.00001F || Math.abs(end.distance(tip) - radius * Math.sqrt(2)) > 0.00001F) {
					throw new AssertionError("Held locator, joint or width mismatch at " + ticks);
				}
			}
		}
	}
	private static void checkHeadwear() throws IOException {
		if (BasinOverlay.solidHeight(BasinHeadwear.BASIN, 267) != 69 || BasinOverlay.solidHeight(BasinHeadwear.BASIN, 1080) != 281) {
			throw new AssertionError("Basin must obscure the top 26% of the screen");
		}
		if (BasinOverlay.solidHeight(BasinHeadwear.BUCKET, 267) != 107 || BasinOverlay.solidHeight(BasinHeadwear.BUCKET, 1080) != 432) {
			throw new AssertionError("Bucket must obscure the top 40% of the screen");
		}
		if (BasinOverlay.fadeHeight(267) != 53 || BasinOverlay.fadeHeight(1080) != 216) {
			throw new AssertionError("Both masks must fade over 20% of the screen");
		}
		for (var headwear : BasinHeadwear.values()) {
			boolean bucket = headwear == BasinHeadwear.BUCKET;
			String name = bucket ? "iron_bucket" : "iron_basin";
			var model = read("geo/entity/tool/" + name + ".geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
			if (FixtureChecks.class.getResource(ROOT + "textures/entity/tool/" + name + ".png") == null) {
				throw new AssertionError("Missing headwear texture: " + name);
			}
			var poses = new PoseStack();
			headwear.alignRim(poses);
			float rim = 0;
			boolean handle = false;
			for (var element : model.getAsJsonArray("bones")) {
				var bone = element.getAsJsonObject();
				String group = bone.get("name").getAsString();
				new FixtureMesh(name).bake(model, group, 0);
				if (group.equals("handle")) {
					handle = !bone.getAsJsonArray("cubes").isEmpty();
				}

				if (!group.equals("root")) {
					continue;
				}

				for (var cube : bone.getAsJsonArray("cubes")) {
					var part = cube.getAsJsonObject();
					rim = Math.max(rim, part.getAsJsonArray("origin").get(1).getAsFloat()
							+ part.getAsJsonArray("size").get(1).getAsFloat());
				}
			}
			var edge = poses.last().pose().transformPosition(new Vector3f(0, rim / 16, 0));
			if (Math.abs(edge.y + (bucket ? 3.0F : 5.0F) / 16) > 0.0001F || handle != bucket) {
				throw new AssertionError("Headwear does not fit the player head: " + name);
			}
			if (bucket) {
				BasinHeadwear.foldHandle(poses);
				var grip = poses.last().pose().transformPosition(new Vector3f(0, 4.5F / 16, 0));
				if (grip.z <= 4.5F / 16) {
					throw new AssertionError("Bucket handle must clear the back of the head");
				}
			}
		}
	}
	private static void checkSounds() throws IOException {
		var definitions = read("sounds");
		var effects = Set.of("ignite", "burn", "sparkler", "firecracker_pop", "firecracker_large_blast",
				"firecracker_snap", "firecracker_string_pop", "firework_launch", "firework_burst",
				"rocket_chair_ignition", "rocket_chair_thrust", "rocket_chair_boost", "rocket_chair_overheat");
		var expected = new HashSet<>(effects);
		var scales = Map.of("guzheng", 2, "erhu_sus", 3, "erhu_stac", 3, "dizi", 4, "dizi_fast", 4, "suona", 4);
		scales.forEach((instrument, first) -> {
			for (int octave = first; octave < first + 3; octave++) {
				for (char note : "cdefgab".toCharArray()) {
					expected.add(instrument + "." + note + octave);
				}
			}
		});
		expected.addAll(Set.of("daluo.hit", "xiaoluo.low", "xiaoluo.high", "naobo.low", "naobo.high"));
		if (!expected.equals(definitions.keySet())) {
			throw new AssertionError("Unexpected sound events: " + definitions.keySet());
		}
		String credits;
		try (var input = FixtureChecks.class.getResourceAsStream("/META-INF/sound-sources.md")) {
			if (input == null) { throw new AssertionError("Missing sound credits"); }
			credits = new String(input.readAllBytes(), StandardCharsets.UTF_8);
		}
		var loops = Map.of("burn", CrossfadeLoopSound.Layer.BURN, "sparkler", CrossfadeLoopSound.Layer.SPARKLER,
				"rocket_chair_thrust", CrossfadeLoopSound.Layer.THRUST, "rocket_chair_overheat", CrossfadeLoopSound.Layer.OVERHEAT);
		var paths = new HashSet<String>();
		for (String name : expected) {
			var sounds = definitions.getAsJsonObject(name).getAsJsonArray("sounds");
			int variants = switch (name) {
				case "firecracker_pop", "firecracker_string_pop" -> 3;
				case "rocket_chair_ignition", "rocket_chair_boost", "rocket_chair_overheat" -> 1;
				case "daluo.hit" -> 2;
				default -> effects.contains(name) ? 2 : 1;
			};
			if (sounds.size() != variants) { throw new AssertionError("Wrong variant count: " + name); }
			for (var entry : sounds) {
				String sound = (entry.isJsonObject() ? entry.getAsJsonObject().get("name") : entry).getAsString();
				if (!sound.startsWith(YearEcho.MOD_ID + ":") || !paths.add(sound)) {
					throw new AssertionError("Foreign or duplicate sound: " + sound);
				}
				String path = sound.substring(sound.indexOf(':') + 1) + ".ogg";
				String license = switch (name.split("[.]", 2)[0]) {
					case "dizi", "dizi_fast" -> "CC BY 4.0";
					case "daluo", "xiaoluo", "naobo" -> "CC BY 4.0 / CC BY 3.0";
					default -> "CC0 1.0";
				};
				if (credits.lines().noneMatch(line -> line.startsWith("| `" + path + "` |") && line.endsWith("| " + license + " |"))) {
					throw new AssertionError("Missing " + license + " credit: " + path);
				}
				try (var input = FixtureChecks.class.getResourceAsStream(ROOT + "sounds/" + path)) {
					if (input == null) { throw new AssertionError("Missing sound: " + path); }
					try (var stream = new JOrbisAudioStream(input)) {
						var format = stream.getFormat();
						int expectedRate = name.startsWith("guzheng.") ? 48000 : 44100;
						if (format.getChannels() != 1 || format.getSampleRate() != expectedRate) {
							throw new AssertionError(path + " has unexpected format " + format);
						}
						int samples = stream.readAll().remaining() / format.getFrameSize();
						var loop = loops.get(name);
						if (samples == 0 || loop != null && samples != loop.durationTicks() * 2205) {
							throw new AssertionError(path + " decoded to " + samples + " frames");
						}
					}
				}
			}
		}
		checkCrossfade();
	}

	private static void checkCrossfade() {
		for (var layer : CrossfadeLoopSound.Layer.values()) {
			for (float pitch : new float[]{0.74F, 0.97F, 1, 1.03F, 1.45F}) {
				float previous = 0;
				int overlap = 0;
				for (float elapsed = 0; elapsed < layer.durationTicks() + pitch; elapsed += pitch) {
					float progress = layer.progress(elapsed);
					float a = CrossfadeLoopSound.outgoing(progress);
					float b = CrossfadeLoopSound.incoming(progress);
					if (!(progress >= previous && progress <= 1 && Math.abs(a * a + b * b - 1) < 1E-6)) {
						throw new AssertionError("Invalid crossfade: " + layer + " at " + elapsed);
					}
					if (progress > 0 && progress < 1) { overlap++; }
					previous = progress;
				}
				if (overlap < 2 || previous != 1 || layer.progress(0) != 0) {
					throw new AssertionError("Missing overlap: " + layer + " at pitch " + pitch);
				}
			}
		}
		if (CrossfadeLoopSound.outgoing(0) != 1 || CrossfadeLoopSound.incoming(0) != 0
				|| Math.abs(CrossfadeLoopSound.outgoing(1)) > 1E-6 || CrossfadeLoopSound.incoming(1) != 1) {
			throw new AssertionError("Wrong crossfade endpoints");
		}
		for (int tick = 0; tick <= 6; tick++) {
			if (Math.abs(CrossfadeLoopSound.release(tick) - Math.max(0, 5 - tick) / 5F) > 1E-6) {
				throw new AssertionError("Incorrect stop fade at tick " + tick);
			}
		}
	}
	private static JsonObject read(String path) throws IOException {
		try (var input = FixtureChecks.class.getResourceAsStream(ROOT + path + ".json")) {
			if (input == null) {
				throw new AssertionError("Missing model: " + path);
			}

			return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static class ChainVertices implements VertexConsumer {
		private final List<Vector3f> centres = new ArrayList<>();
		private final Vector3f sum = new Vector3f();
		private int count;

		boolean hasFaceAt(Vector3f point) {
			return centres.stream().anyMatch(centre -> centre.distance(point) < 1.0E-5F);
		}
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			sum.add(x, y, z);
			if (++count % 4 == 0) {
				centres.add(new Vector3f(sum).mul(0.25F));
				sum.zero();
			}
			return this;
		}
		@Override public VertexConsumer setColor(int red, int green, int blue, int alpha) { return this; }
		@Override public VertexConsumer setUv(float u, float v) { return this; }
		@Override public VertexConsumer setUv1(int u, int v) { return this; }
		@Override public VertexConsumer setUv2(int u, int v) { return this; }
		@Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
	}
}
