package top.ctnstudio.yearecho.client.creative;

import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.api.creative.CreativeTabLayout;
import top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil;

import java.util.ArrayList;
import java.util.List;

public final class CreativeTabScreenState {
	static final int BANNER_ROWS = 2;
	final List<Banner> banners = new ArrayList<>();
	private int rows;

	static int nextRow(int size) {
		return Math.ceilDiv(size, CreativeTabBannerUtil.COLUMNS);
	}

	public void clear() {
		banners.clear();
		rows = 0;
	}

	public void apply(CreativeTabLayout layout, List<ItemStack> slots) {
		clear();
		var remaining = new ArrayList<>(slots);
		remaining.removeIf(ItemStack::isEmpty);
		slots.clear();
		for (var group : layout.groups()) {
			var members = remaining.stream().filter(group::matches).toList();
			if (members.isEmpty()) {
				continue;
			}
			if (group.sprite() != null) {
				int row = nextRow(slots.size());
				banners.add(new Banner(row, group));
				int end = (row + BANNER_ROWS) * CreativeTabBannerUtil.COLUMNS;
				while (slots.size() < end) {
					slots.add(ItemStack.EMPTY);
				}
			}
			slots.addAll(members);
			remaining.removeIf(group::matches);
		}
		slots.addAll(remaining);
		rows = nextRow(slots.size());
	}

	public boolean isBannerSlot(int index, float scroll) {
		if (index < 0 || index >= CreativeTabBannerUtil.VISIBLE_SLOTS || banners.isEmpty()) {
			return false;
		}
		int row = firstRow(scroll) + CreativeTabBannerUtil.visibleRow(index);
		for (var banner : banners) {
			if (row >= banner.row() && row < banner.row() + BANNER_ROWS) {
				return true;
			}
		}
		return false;
	}

	int firstRow(float scroll) {
		return CreativeTabBannerUtil.firstRow(scroll, Math.max(0, rows - CreativeTabBannerUtil.VISIBLE_ROWS));
	}

	public interface Access {
		CreativeTabScreenState yearEcho$creativeState();

		float yearEcho$scroll();
	}

	record Banner(int row, CreativeTabLayout.Group group) {
	}
}
