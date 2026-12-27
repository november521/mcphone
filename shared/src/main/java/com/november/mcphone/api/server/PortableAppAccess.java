package com.november.mcphone.api.server;

import com.november.mcphone.api.MCphoneApi;
import com.november.mcphone.core.PhoneItem;
import com.november.mcphone.platform.ModPresence;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** API 8。附属在注册网络和 App 前查询归属，购买与设备检查只信任服务端数据。 */
public final class PortableAppAccess {

    private PortableAppAccess() {}

    /** 两端一致。旧版工坊也使用同一 mod id，必须同时具备接管入口。 */
    public static boolean isProvidedBy(ResourceLocation appId, String providerModId) {
        if (appId == null || !"mcphone".equals(appId.getNamespace())
                || !"ender_chest".equals(appId.getPath()) || !"mcphone_workshop".equals(providerModId)
                || !ModPresence.isLoaded(providerModId)) return false;
        try {
            // 入口自身会查询本方法，探测时不要触发它的静态初始化。
            Class.forName("com.november.mcphone.workshop.ender.EnderChestAccess", false,
                    PortableAppAccess.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }

    /** 严格查询已购记录，未报价和创造模式都不算购买。 */
    public static boolean hasPurchased(ServerPlayer player, ResourceLocation appId) {
        return MCphoneApi.hasPurchasedApp(player, appId);
    }

    /** 开启时传 ItemStack.EMPTY，菜单存续时传服务端菜单的 getCarried()。 */
    public static boolean isDeviceCarried(Player player, ItemStack carried) {
        return player != null && ((carried != null && PhoneItem.isDevice(carried))
                || PhoneItem.isCarriedBy(player));
    }
}
