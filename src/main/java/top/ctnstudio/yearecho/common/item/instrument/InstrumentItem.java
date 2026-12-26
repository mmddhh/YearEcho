package top.ctnstudio.yearecho.common.item.instrument;

import top.ctnstudio.yearecho.common.music.InstrumentType;
import net.minecraft.world.item.Item;

public class InstrumentItem extends Item {
	private final InstrumentType type;

	public InstrumentItem(InstrumentType type, Properties properties) {
		super(properties);
		this.type = type;
	}

	@Override
	public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(
			net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player,
			net.minecraft.world.InteractionHand hand) {
		if (hand != net.minecraft.world.InteractionHand.MAIN_HAND || !canPlayInHand()) {
			return super.use(level, player, hand);
		}
		if (level.isClientSide()) top.ctnstudio.yearecho.client.instrument.ClientEventHandler.startHeldInstrument();
		return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
	}

	public boolean canPlayInHand() { return type != InstrumentType.GUZHENG; }

	public InstrumentType getType() { return type; }
}
