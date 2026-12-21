package top.ctnstudio.yearecho.client.creative;

import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.api.creative.CreativeTabLayout;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class CreativeChecks {
	public static void run() throws IOException {
		checkSidebar();
		checkModels();
	}

	private static void checkSidebar() {
		var state = new CreativeTabScreenState();
		var tab = CreativeModeTab.builder().build();
		var layout = CreativeTabLayout.builder();
		for (int index = 0; index < 11; index++) {
			var label = Component.literal(Integer.toString(index));
			layout.filter(label, label, stack -> true);
			if (index == 3) {
				state.activate(tab, layout.build(), List.of());
				check(state.buttons().size() == 5, "Four filters should not require paging");
				check(state.visibleItems().isEmpty(), "Empty menu was padded");
				var toggles = CreativeTabLayout.builder().toggleFilters();
				for (var filter : layout.build().filters()) {
					toggles.filter(filter.label(), filter.title(), filter::matches);
				}
				state.activate(tab, toggles.build(), List.of());
				check(state.buttons().size() == 4, "Toggle filters must not display an extra All button");
				check(state.activateControl(0) && state.buttons().get(0).selected, "First filter not selected");
				check(state.activateControl(0) && state.buttons().stream().noneMatch(button -> button.selected),
						"Second click should show all items");
				check(CreativeSidebar.hitTest(60, 56, 4, state.sidebarWidth(), 4, 75) == 0, "Wide label not clickable");
			}
		}
		state.activate(tab, layout.build(), List.of());
		check(state.activateControl(2), "Choosing a different filter must refresh the menu");
		check(!state.activateControl(6), "Paging filters must not reset the menu");
		check(state.buttons().get(1).target == 5, "Second filter page starts at the wrong index");
		int count = state.buttons().size();
		int left = CreativeSidebar.left(60, state.sidebarWidth());
		check(left + CreativeSidebar.WIDTH <= 60, "Sidebar overlaps inventory");
		for (int row = 0; row < count; row++) {
			int top = CreativeSidebar.top(56, count, row);
			check(CreativeSidebar.hitTest(60, 56, count, state.sidebarWidth(), left, top) == row, "Button hit mismatch");
			check(CreativeSidebar.hitTest(60, 56, count, state.sidebarWidth(), left, top + CreativeSidebar.HEIGHT) == -1, "Gap is clickable");
		}
		check(CreativeSidebar.hitTest(60, 56, count, state.sidebarWidth(), 245, 166) == -1, "Right pager still captures clicks");
		check(!state.activateControl(7) && state.buttons().size() == 3, "Last filter page is incorrect");
		check(!state.activateControl(2) && !state.activateControl(6), "Going back refreshed the menu");
		check(state.buttons().get(2).selected, "Paging changed the active filter");
	}

	private static void checkModels() throws IOException {
		var root = CreativeChecks.class.getResource("/assets/" + YearEcho.MOD_ID + "/");
		check(root != null, "Missing assets on verification classpath");
		Path assets = Path.of(URI.create(root.toExternalForm()));
		try (var files = Files.walk(assets.resolve("models"))) {
			for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
				var model = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
				check(model.size() > 0, "Invisible empty model: " + file);
				if (model.has("parent") && "minecraft:item/generated".equals(model.get("parent").getAsString())) {
					String layer = model.getAsJsonObject("textures").get("layer0").getAsString();
					check(!layer.equals("minecraft:missingno"), "Generated item skips missingno: " + file);
					if (layer.startsWith(YearEcho.MOD_ID + ":")) {
						Path texture = assets.resolve("textures").resolve(layer.substring(layer.indexOf(':') + 1) + ".png");
						check(Files.isRegularFile(texture), "Missing item texture: " + texture);
					}
				}
			}
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
