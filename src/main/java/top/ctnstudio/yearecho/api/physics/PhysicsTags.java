package top.ctnstudio.yearecho.api.physics;

import net.minecraft.nbt.CompoundTag;

public class PhysicsTags {
	public static double readDouble(CompoundTag tag, String key) {
		return tag.getDouble(key);
	}

	public static void writeDouble(CompoundTag tag, String key, double value) {
		tag.putDouble(key, value);
	}

	public static byte[] readByteArray(CompoundTag tag, String key) {
		return tag.getByteArray(key);
	}

	public static void writeByteArray(CompoundTag tag, String key, byte[] value) {
		tag.putByteArray(key, value);
	}
}
