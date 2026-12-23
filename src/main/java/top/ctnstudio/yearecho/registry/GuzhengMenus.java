package top.ctnstudio.yearecho.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.gameplay.festival.GuzhengMenu;

public class GuzhengMenus {
	public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YearEcho.MOD_ID);
	public static final DeferredHolder<MenuType<?>, MenuType<GuzhengMenu>> GUZHENG = MENUS.register("guzheng",
			() -> new MenuType<>(GuzhengMenu::new, FeatureFlags.DEFAULT_FLAGS));
}
