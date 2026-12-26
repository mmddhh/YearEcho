package top.ctnstudio.yearecho.client.instrument;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(value = Dist.CLIENT)
public class ModKeyBindings {
	public static final KeyMapping PERFORMANCE_MODE = new KeyMapping(
			"key.yearecho.performance", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.yearecho");
	public static final KeyMapping BOW = new KeyMapping(
			"key.yearecho.bow", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.yearecho");
	public static final KeyMapping RECORD = new KeyMapping(
			"key.yearecho.record", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.yearecho");

	// 数字键1-7
	public static final KeyMapping KEY_1 = new KeyMapping("key.yearecho.note1", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_1, "key.categories.yearecho");
	public static final KeyMapping KEY_2 = new KeyMapping("key.yearecho.note2", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_2, "key.categories.yearecho");
	public static final KeyMapping KEY_3 = new KeyMapping("key.yearecho.note3", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_3, "key.categories.yearecho");
	public static final KeyMapping KEY_4 = new KeyMapping("key.yearecho.note4", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_4, "key.categories.yearecho");
	public static final KeyMapping KEY_5 = new KeyMapping("key.yearecho.note5", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_5, "key.categories.yearecho");
	public static final KeyMapping KEY_6 = new KeyMapping("key.yearecho.note6", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_6, "key.categories.yearecho");
	public static final KeyMapping KEY_7 = new KeyMapping("key.yearecho.note7", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_7, "key.categories.yearecho");

	// 八度切换键
	public static final KeyMapping OCTAVE_UP = new KeyMapping("key.yearecho.octave_up", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_KP_ADD, "key.categories.yearecho");
	public static final KeyMapping OCTAVE_DOWN = new KeyMapping("key.yearecho.octave_down", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_KP_SUBTRACT, "key.categories.yearecho");

	public static final KeyMapping ENSEMBLE_LOBBY = new KeyMapping(
			"key.yearecho.ensemble", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.yearecho");

	@SubscribeEvent
	public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
		event.register(PERFORMANCE_MODE);
		event.register(ENSEMBLE_LOBBY);
		event.register(RECORD);
		event.register(BOW);
		event.register(KEY_1);
		event.register(KEY_2);
		event.register(KEY_3);
		event.register(KEY_4);
		event.register(KEY_5);
		event.register(KEY_6);
		event.register(KEY_7);
		event.register(OCTAVE_UP);
		event.register(OCTAVE_DOWN);
	}
}