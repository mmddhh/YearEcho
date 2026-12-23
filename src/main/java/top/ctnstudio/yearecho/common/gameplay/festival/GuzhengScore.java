package top.ctnstudio.yearecho.common.gameplay.festival;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public class GuzhengScore {
	public static final int MAX_NOTES = 512;
	public static final int MAX_TICKS = 20 * 180;
	public static final int KEYS = 21;
	public static final String TAG = "yearecho_guzheng";
	public static final int[] SCALE = {0, 2, 4, 5, 7, 9, 11};

	// 最低 8 位存琴键编号，其余位存相对服务端起始刻的偏移量。
	public static int encode(int tick, int key) {
		return (tick << 8) | key;
	}

	public static int[] read(ItemStack sheet) {
		if (!sheet.is(YearEchoItems.SHEET_MUSIC.get())) {
			return new int[0];
		}
		int[] notes = sheet.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntArray(TAG);
		if (notes.length > MAX_NOTES) {
			return new int[0];
		}
		int previous = -1;
		int chord = 0;
		for (int entry : notes) {
			int tick = entry >>> 8;
			int key = entry & 255;
			if (tick < previous || tick > MAX_TICKS || key >= KEYS) {
				return new int[0];
			}
			if (tick != previous) {
				chord = 0;
			}
			if ((chord & (1 << key)) != 0 || Integer.bitCount(chord) >= 7) {
				return new int[0];
			}
			chord |= 1 << key;
			previous = tick;
		}
		return notes;
	}

	public static ItemStack write(int[] notes) {
		ItemStack sheet = new ItemStack(YearEchoItems.SHEET_MUSIC.get());
		CustomData.update(DataComponents.CUSTOM_DATA, sheet, tag -> tag.putIntArray(TAG, notes));
		return sheet;
	}

	public static void play(ServerLevel level, BlockPos pos, int key) {
		var sound = switch (key / 7) {
			case 0 -> SoundEvents.NOTE_BLOCK_GUITAR;
			case 1 -> SoundEvents.NOTE_BLOCK_HARP;
			default -> SoundEvents.NOTE_BLOCK_FLUTE;
		};
		// 原版音符采样以升 F 为中心音，变调范围必须落在声音引擎支持的区间内。
		float pitch = (float) Math.pow(2, (SCALE[key % 7] - 6) / 12.0);
		level.playSound(null, pos, sound.value(), SoundSource.RECORDS, 1.0F, pitch);
		level.sendParticles(ParticleTypes.NOTE, pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5,
				0, key / 24.0, 0, 0, 1);
	}
}
