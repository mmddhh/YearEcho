package top.ctnstudio.yearecho.world.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import top.ctnstudio.yearecho.common.gameplay.festival.GuzhengScore;
import top.ctnstudio.yearecho.world.block.festival.GuzhengStandBlock;
import top.ctnstudio.yearecho.registry.GuzhengMenus;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Arrays;

public class GuzhengMenu extends AbstractContainerMenu {
	public static final int RECORD = 21;
	public static final int REPLAY = 22;
	private final DataSlot recording = addDataSlot(DataSlot.standalone());
	private final DataSlot playing = addDataSlot(DataSlot.standalone());
	private final DataSlot count = addDataSlot(DataSlot.standalone());
	private final Player owner;
	private final Level level;
	private final BlockPos pos;
	private final int[] notes = new int[GuzhengScore.MAX_NOTES];
	private int[] playback = new int[0];
	private int cursor;
	private long started;
	private long lastKeyTick = -1;
	private long lastControlTick = -20;
	private int chord;

	public GuzhengMenu(int id, Inventory inventory) {
		this(id, inventory, BlockPos.ZERO);
	}

	private GuzhengMenu(int id, Inventory inventory, BlockPos pos) {
		super(GuzhengMenus.GUZHENG.get(), id);
		this.owner = inventory.player;
		this.level = owner.level();
		this.pos = pos.immutable();
	}

	public static void open(ServerPlayer player, BlockPos pos, ItemStack held) {
		int[] score = GuzhengScore.read(held);
		if (held.is(YearEchoItems.SHEET_MUSIC.get()) && score.length == 0) {
			player.displayClientMessage(Component.translatable("gui.yearecho.guzheng.empty"), true);
		}
		player.openMenu(new SimpleMenuProvider((id, inventory, user) -> {
			GuzhengMenu menu = new GuzhengMenu(id, inventory, pos);
			menu.playback = score;
			if (score.length > 0) {
				menu.replay();
			}
			return menu;
		}, YearEchoItems.GUZHENG.get().getDescription()));
	}

	public boolean recording() {
		return recording.get() != 0;
	}

	public boolean playing() {
		return playing.get() != 0;
	}

	public int count() {
		return count.get();
	}

	@Override
	public boolean stillValid(Player player) {
		if (level.isClientSide()) {
			return true;
		}
		if (player != owner || player.level() != level || !player.isAlive() || player.isSpectator()
				|| !pos.closerToCenterThan(player.position(), 6) || !level.hasChunkAt(pos)) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		return state.getBlock() instanceof GuzhengStandBlock && state.getValue(GuzhengStandBlock.HAS_GUZHENG);
	}

	@Override
	public boolean clickMenuButton(Player player, int key) {
		if (!(level instanceof ServerLevel server) || player.containerMenu != this || !stillValid(player)) {
			return false;
		}
		long now = level.getGameTime();
		if (key == RECORD || key == REPLAY) {
			if (now - lastControlTick < 4) {
				return false;
			}
			lastControlTick = now;
			if (key == REPLAY) {
				if (recording() || playback.length == 0) {
					return false;
				}
				if (playing()) {
					playing.set(0);
				} else {
					replay();
				}
			} else {
				if (playing()) {
					return false;
				} else {
				if (recording()) {
						finish();
					} else {
						recording.set(1);
						started = now;
						count.set(0);
					}
			}
			}
			return true;
		}
		if (playing() || key < 0 || key >= GuzhengScore.KEYS) {
			return false;
		}
		if (lastKeyTick != now) {
			lastKeyTick = now;
			chord = 0;
		}
		if ((chord & (1 << key)) != 0 || Integer.bitCount(chord) >= 7) {
			return false;
		}
		chord |= 1 << key;
		GuzhengScore.play(server, pos, key);
		if (recording()) {
			if (now - started <= GuzhengScore.MAX_TICKS) {
				notes[count()] = GuzhengScore.encode((int) (now - started), key);
				count.set(count() + 1);
			}
			if (count() == notes.length || now - started >= GuzhengScore.MAX_TICKS) {
				finish();
			}
		} else {
			count.set(Math.min(Short.MAX_VALUE, count() + 1));
		}
		return true;
	}

	private void finish() {
		recording.set(0);
		if (count() == 0) {
			return;
		}
		playback = Arrays.copyOf(notes, count());
		ItemStack sheet = GuzhengScore.write(playback);
		if (!owner.addItem(sheet)) {
			owner.drop(sheet, false);
		}
	}

	private void replay() {
		playing.set(1);
		count.set(0);
		cursor = 0;
		started = level.getGameTime();
	}

	@Override
	public void broadcastChanges() {
		// 原版每个服务端游戏刻都会同步当前菜单，额外同步时要避免同一个音符播放两次。
		if (level instanceof ServerLevel server && owner.containerMenu == this && stillValid(owner)) {
			long elapsed = level.getGameTime() - started;
			if (recording() && elapsed >= GuzhengScore.MAX_TICKS) {
				finish();
			}
			if (playing()) {
				while (cursor < playback.length && (playback[cursor] >>> 8) <= elapsed) {
					GuzhengScore.play(server, pos, playback[cursor++] & 255);
				}
				count.set(cursor);
				if (cursor == playback.length) {
					playing.set(0);
				}
			}
		}
		super.broadcastChanges();
	}

	@Override
	public void removed(Player player) {
		if (!level.isClientSide() && recording()) finish();
		super.removed(player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slot) {
		return ItemStack.EMPTY;
	}
}
