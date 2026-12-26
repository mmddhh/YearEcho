package top.ctnstudio.yearecho.api.physics;

import java.util.UUID;
import org.joml.Quaternionf;
import net.minecraft.nbt.Tag;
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

	public static UUID anchorId(CompoundTag tag) {
		return tag.getUUID("Anchor");
	}

	public static long anchorChunk(CompoundTag tag) {
		return tag.getLong("Chunk");
	}

	public static CompoundTag contact(CompoundTag tag) {
		return tag.getCompound("PivotContact");
	}

	public static void writeAnchor(CompoundTag tag, UUID anchor) {
		tag.putUUID("Anchor", anchor);
	}

	public static Quaternionf readRotation(CompoundTag pose) {
		if (!pose.contains("W", Tag.TAG_ANY_NUMERIC)) {
			return new Quaternionf();
		}
		return new Quaternionf(pose.getFloat("X"), pose.getFloat("Y"), pose.getFloat("Z"), pose.getFloat("W"));
	}
}
