package com.november.mcphone.core.menu;

import com.november.mcphone.MCphone;
import com.november.mcphone.feature.music.menu.DiscBayMenu;
import com.november.mcphone.feature.terminal.menu.TerminalSlotMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Supplier;

/**
 * 菜单类型注册。
 *
 * 注册唱片仓和手机终端卡槽的容器菜单。
 *
 * 注册在 MCphone 构造函数中挂到模组总线。
 */
public final class ModMenus {

    private ModMenus() {}

    // Registries.MENU（那边）→ ForgeRegistries.MENU_TYPES（这边），见第 6 条
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, MCphone.MODID);

    /**
     * 手机终端卡槽 —— 一个终端格 ＋ 玩家背包，形状和下面的唱片仓一样。
     *
     * 客户端与服务端共用同一个构造，卡槽的内容由
     * {@link com.november.mcphone.feature.terminal.TerminalSlot} 自己发包同步（这一支的
     * capability 没有 NeoForge 那种 .sync()），客户端本来就读得到，不必等原版的容器同步包。
     */
    public static final Supplier<MenuType<TerminalSlotMenu>> TERMINAL_SLOT =
            MENUS.register("terminal_slot", () -> new MenuType<>(
                    TerminalSlotMenu::new,
                    FeatureFlags.DEFAULT_FLAGS));

    /**
     * 唱片仓 —— 一个唱片格 ＋ 玩家背包。
     *
     * 存在的理由是手机界面里没有背包：不开这个界面的话，玩家想把一张唱片
     * 放进手机就得先关手机、把唱片翻到主手、再开手机。见 {@link DiscBayMenu}。
     *
     * 同样地，这里的工厂是【客户端】用的，服务端 openMenu 时自己 new。
     */
    public static final Supplier<MenuType<DiscBayMenu>> DISC_BAY =
            MENUS.register("disc_bay", () -> new MenuType<>(
                    DiscBayMenu::new,
                    FeatureFlags.DEFAULT_FLAGS));
}
