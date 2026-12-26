package top.ctnstudio.yearecho.client.effect;

import net.minecraft.world.phys.Vec3;

public class FuseSound {
	public static void sustain(Object source, Vec3 position, boolean sparkler) {
		var layer = sparkler ? CrossfadeLoopSound.Layer.SPARKLER : CrossfadeLoopSound.Layer.BURN;
		layer.sustain(source, position, sparkler ? 0.55F : 0.15F, 1);
	}
}
