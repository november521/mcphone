package com.november.mcphone.core.menu;

import com.november.mcphone.MCphone;
import com.november.mcphone.feature.music.menu.DiscBayMenu;
import com.november.mcphone.feature.terminal.menu.TerminalSlotMenu;
import com.november.mcphone.platform.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

/**
 * 菜单类型注册。
 *
 * 注册唱片仓和手机终端卡槽的容器菜单。
 *
 * 注册在 MCphone.onInitialize 中调用。
 */
public final class ModMenus {

    private ModMenus() {}

    /**
     * 手机终端卡槽 —— 一个终端格 ＋ 玩家背包，形状和下面的唱片仓一样。
     *
     * 客户端与服务端共用同一个构造，卡槽的内容是
     * 玩家附件（见 {@link com.november.mcphone.feature.terminal.TerminalSlot}），
     * 服务端在写入与登录时都会把值推给客户端（Fabric 1.21.1 的附件没有自动
     * 同步，走的是手工的 {@code SyncPhoneTerminalPacket}），客户端本来就读得到，
     * 不必等原版的容器同步包。
     */
    public static final Holder<MenuType<TerminalSlotMenu>> TERMINAL_SLOT = Holder.of(new MenuType<>(
            TerminalSlotMenu::new,
            FeatureFlags.DEFAULT_FLAGS));

    /**
     * 唱片仓 —— 一个唱片格 ＋ 玩家背包。
     *
     * 存在的理由是手机界面里没有背包：不开这个界面的话，玩家想把一张唱片
     * 放进手机就得先关手机、把唱片翻到主手、再开手机。见 {@link DiscBayMenu}。
     */
    public static final Holder<MenuType<DiscBayMenu>> DISC_BAY = Holder.of(new MenuType<>(
            DiscBayMenu::new,
            FeatureFlags.DEFAULT_FLAGS));

    /** 由 MCphone.onInitialize 调用 */
    public static void register() {
        Registry.register(BuiltInRegistries.MENU,
                ResourceLocation.fromNamespaceAndPath(MCphone.MODID, "terminal_slot"),
                TERMINAL_SLOT.get());
        Registry.register(BuiltInRegistries.MENU,
                ResourceLocation.fromNamespaceAndPath(MCphone.MODID, "disc_bay"),
                DISC_BAY.get());
    }
}
