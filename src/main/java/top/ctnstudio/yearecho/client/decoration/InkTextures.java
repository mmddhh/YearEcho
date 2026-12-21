package top.ctnstudio.yearecho.client.decoration;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.decoration.Ink;

import java.util.LinkedHashMap;
import java.util.Map;

final class InkTextures {
	private static final int SIZE = Ink.SIZE;
	private static final int CAPACITY = 128;
	private static final int MAX_VISIBLE = 1024;
	private static final Map<String, ResourceLocation> PAPER = new LinkedHashMap<>();
	private static final Map<String, Slot> CACHE = new LinkedHashMap<>(CAPACITY, 0.75F, true);
	private static long frame;

	static ResourceLocation paper(String name) {
		return PAPER.computeIfAbsent(name, key -> YearEcho.id("textures/block/decoration/" + key + ".png"));
	}

	static void nextFrame() {
		frame++;
	}

	static @Nullable ResourceLocation ink(String tile) {
		Slot slot = CACHE.get(tile);
		if (slot == null) {
			if (CACHE.size() >= CAPACITY) {
				var oldest = CACHE.entrySet().iterator().next();
				if (frame - oldest.getValue().lastUsed > 1) {
					slot = CACHE.remove(oldest.getKey());
				} else if (CACHE.size() >= MAX_VISIBLE) {
					return null;
				}
			}
			if (slot == null) {
				slot = new Slot(CACHE.size());
			}
			upload(slot.texture, Ink.decode(tile));
			CACHE.put(tile, slot);
		}
		slot.lastUsed = frame;
		return slot.id;
	}

	private static void upload(DynamicTexture texture, byte[] pixels) {
		var image = texture.getPixels();
		for (int row = 0; row < SIZE; row++) {
			for (int column = 0; column < SIZE; column++) {
				image.setPixelRGBA(column, row, pixels[row * SIZE + column] << 24);
			}
		}
		texture.upload();
	}

	private static final class Slot {
		private final ResourceLocation id;
		private final DynamicTexture texture = new DynamicTexture(SIZE, SIZE, true);
		private long lastUsed;

		Slot(int index) {
			id = YearEcho.id("ink/" + index);
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
	}

	static final class Preview {
		private final ResourceLocation id;
		private DynamicTexture texture;
		private byte[] previous;

		Preview(int index) {
			id = YearEcho.id("ink/edit_" + index);
		}

		ResourceLocation update(byte[] pixels) {
			if (texture == null) {
				texture = new DynamicTexture(SIZE, SIZE, true);
				Minecraft.getInstance().getTextureManager().register(id, texture);
			}
			if (pixels != previous) {
				upload(texture, pixels);
				previous = pixels;
			}
			return id;
		}

		void release() {
			if (texture != null) {
				Minecraft.getInstance().getTextureManager().release(id);
			}
			texture = null;
			previous = null;
		}
	}
}
