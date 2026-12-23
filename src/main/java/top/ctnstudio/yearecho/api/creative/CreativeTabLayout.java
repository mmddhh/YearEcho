package top.ctnstudio.yearecho.api.creative;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.YearEcho;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** 描述创造标签页中的分类、分组和筛选方式。 */
public class CreativeTabLayout {
	/** 保留给未命中分组的物品，不能用作自定义分组标识。 */
	public static final ResourceLocation UNGROUPED = YearEcho.id("ungrouped");
	public static final String ALL_TITLE_KEY = "creative.yearecho.all";
	public static final String OTHER_TITLE_KEY = "creative.yearecho.other";
	public static final String SELECT_CATEGORY_KEY = "creative.yearecho.category.select";

	private static final Map<ResourceKey<CreativeModeTab>, CreativeTabLayout> LAYOUTS = new ConcurrentHashMap<>();

	private final List<Category> categories;
	private final List<Group> groups;
	private final List<Filter> filters;
	private final boolean toggleFilters;

	private CreativeTabLayout(List<Category> categories, List<Group> groups, List<Filter> filters, boolean toggleFilters) {
		this.categories = List.copyOf(categories);
		this.groups = groups.stream().sorted(Comparator.comparingInt(Group::priority)).toList();
		this.filters = List.copyOf(filters);
		this.toggleFilters = toggleFilters;
	}

	/** 创建独立的标签页布局构建器。 */
	public static Builder builder() {
		return new Builder();
	}

	/** 按标签页键注册布局，重复注册会抛出异常。 */
	public static void register(ResourceKey<CreativeModeTab> tab, CreativeTabLayout layout) {
		if (LAYOUTS.putIfAbsent(tab, layout) != null) {
			throw new IllegalStateException("A creative tab layout is already registered for " + tab.location());
		}
	}

	/** 查询标签页布局，未注册时返回空值。 */
	public static @Nullable CreativeTabLayout find(CreativeModeTab tab) {
		return BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(tab).map(LAYOUTS::get).orElse(null);
	}

	/** 创建按物品注册项匹配的条件。 */
	public static Predicate<ItemStack> item(Holder<Item> item) {
		Objects.requireNonNull(item);
		return stack -> stack.is(item);
	}

	/** 创建按物品标签匹配的条件。 */
	public static Predicate<ItemStack> tag(TagKey<Item> tag) {
		Objects.requireNonNull(tag);
		return stack -> stack.is(tag);
	}

	private static Predicate<ItemStack> anyOf(List<Predicate<ItemStack>> members) {
		if (members.isEmpty()) {
			throw new IllegalArgumentException("A creative tab category or group requires at least one matcher");
		}
		return stack -> {
			for (Predicate<ItemStack> member : members) {
				if (member.test(stack)) {
					return true;
				}
			}
			return false;
		};
	}

	/** 按声明顺序返回只读分类列表。 */
	public List<Category> categories() {
		return categories;
	}

	/** 按优先级从小到大返回分组。 */
	public List<Group> groups() {
		return groups;
	}

	/** 判断此布局是否使用开关式筛选。 */
	public boolean usesToggleFilters() {
		return toggleFilters;
	}

	/** 按声明顺序返回筛选项。 */
	public List<Filter> filters() {
		return filters;
	}

	/** 收集同一创造标签页的布局声明。 */
	public static class Builder {
		private final List<Category> categories = new ArrayList<>();
		private final List<Group> groups = new ArrayList<>();
		private final List<Filter> filters = new ArrayList<>();
		private final HashSet<ResourceLocation> categoryIds = new HashSet<>();
		private final HashSet<ResourceLocation> groupIds = new HashSet<>();
		private boolean toggleFilters;

		/** 添加分类，任一成员条件匹配即可归入。 */
		public Builder category(ResourceLocation id, Component title, List<Predicate<ItemStack>> members) {
			Category category = new Category(id, title, anyOf(List.copyOf(members)));
			if (!categoryIds.add(id)) {
				throw new IllegalArgumentException("Duplicate creative tab category: " + id);
			}
			categories.add(category);
			return this;
		}

		/** 注册唯一的分组标识、优先级、可选图标和初始展开状态。 */
		public Builder group(
				ResourceLocation id,
				Component title,
				int priority,
				@Nullable ResourceLocation sprite,
				boolean defaultExpanded,
				List<Predicate<ItemStack>> members) {
			if (UNGROUPED.equals(id)) {
				throw new IllegalArgumentException("Reserved creative tab group ID: " + id);
			}
			Group group = new Group(id, title, priority, sprite, defaultExpanded, anyOf(List.copyOf(members)));
			if (!groupIds.add(id)) {
				throw new IllegalArgumentException("Duplicate creative tab group: " + id);
			}
			groups.add(group);
			return this;
		}

		/** 在已注册的父分组下添加子分组。 */
		public Builder childGroup(ResourceLocation parent, ResourceLocation id, Component title, int priority,
		                          boolean expanded, Predicate<ItemStack> matcher) {
			if (!groupIds.contains(parent)) {
				throw new IllegalArgumentException("Missing parent group " + parent);
			}
			group(id, title, priority, null, expanded, List.of(matcher));
			groups.get(groups.size() - 1).parent = parent;
			return this;
		}

		/** 启用开关式筛选。 */
		public Builder toggleFilters() {
			this.toggleFilters = true;
			return this;
		}

		/** 添加带有短标签、标题和匹配条件的筛选项。 */
		public Builder filter(Component label, Component title, Predicate<ItemStack> matcher) {
			filters.add(new Filter(label, title, matcher));
			return this;
		}

		/** 生成当前布局快照。 */
		public CreativeTabLayout build() {
			return new CreativeTabLayout(categories, groups, filters, toggleFilters);
		}
	}

	/** 展示筛选标签并决定物品是否命中。 */
	public static class Filter {
		private final Component label;
		private final Component title;
		private final Predicate<ItemStack> matcher;

		private Filter(Component label, Component title, Predicate<ItemStack> matcher) {
			this.label = label.copy();
			this.title = title.copy();
			this.matcher = matcher;
		}

		/** 返回筛选按钮上的短标签。 */
		public Component label() {
			return label.copy();
		}

		/** 返回筛选项的完整标题。 */
		public Component title() {
			return title.copy();
		}

		/** 判断物品是否符合此筛选条件。 */
		public boolean matches(ItemStack stack) {
			return matcher.test(stack);
		}
	}

	/** 按条件收纳物品的顶级分类。 */
	public static class Category {
		private final ResourceLocation id;
		private final Component title;
		private final Predicate<ItemStack> matcher;

		private Category(ResourceLocation id, Component title, Predicate<ItemStack> matcher) {
			this.id = Objects.requireNonNull(id);
			this.title = title.copy();
			this.matcher = matcher;
		}

		/** 返回分类在布局内的标识。 */
		public ResourceLocation id() {
			return id;
		}

		/** 返回分类展示标题。 */
		public Component title() {
			return title.copy();
		}

		/** 判断物品是否属于此分类。 */
		public boolean matches(ItemStack stack) {
			return matcher.test(stack);
		}
	}

	/** 可折叠的物品分组，支持父子关系。 */
	public static class Group {
		private final ResourceLocation id;
		private final Component title;
		private final int priority;
		private final @Nullable ResourceLocation sprite;
		private final boolean defaultExpanded;
		private final Predicate<ItemStack> matcher;
		private @Nullable ResourceLocation parent;

		private Group(ResourceLocation id, Component title, int priority, @Nullable ResourceLocation sprite,
		              boolean defaultExpanded, Predicate<ItemStack> matcher) {
			this.id = Objects.requireNonNull(id);
			this.title = title.copy();
			this.priority = priority;
			this.sprite = sprite;
			this.defaultExpanded = defaultExpanded;
			this.matcher = matcher;
		}

		/** 返回父分组标识，顶级分组返回空值。 */
		public @Nullable ResourceLocation parent() {
			return parent;
		}

		/** 返回分组在布局内的唯一标识。 */
		public ResourceLocation id() {
			return id;
		}

		/** 返回分组标题。 */
		public Component title() {
			return title.copy();
		}

		/** 返回排序优先级，数值小的分组排在前面。 */
		public int priority() {
			return priority;
		}

		/** 返回分组图标，未指定时返回空值。 */
		public @Nullable ResourceLocation sprite() {
			return sprite;
		}

		/** 判断分组首次显示时是否展开。 */
		public boolean defaultExpanded() {
			return defaultExpanded;
		}

		/** 判断物品是否命中本组成员条件。 */
		public boolean matches(ItemStack stack) {
			return matcher.test(stack);
		}
	}
}
