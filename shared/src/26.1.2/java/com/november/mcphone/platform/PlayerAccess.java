package com.november.mcphone.platform;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.MinecraftServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import java.util.Optional;
import java.util.UUID;
/** 原版玩家名称缓存、提示和管理权限的版本接缝。 */
public final class PlayerAccess {
    private PlayerAccess() {}
    public static String name(Player p) { return p.getGameProfile().name(); }
    public static Optional<String> cachedName(MinecraftServer server,UUID id) {
        var cache=server.services().nameToIdCache();
        return cache==null?Optional.empty():cache.get(id).map(p -> p.name());
    }
    public static void message(Player p,Component text,boolean overlay) {
        if(overlay) p.sendOverlayMessage(text); else p.sendSystemMessage(text);
    }
    public static boolean admin(CommandSourceStack source) {
        return source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN);
    }

    public static Component itemName(net.minecraft.world.level.ItemLike item) {
        // 客户端进世界前可能已经在装载商店报价，此时创建 ItemStack 会抛出异常。
        if (!item.asItem().builtInRegistryHolder().areComponentsBound()) {
            return Component.translatable(item.asItem().getDescriptionId());
        }
        return new net.minecraft.world.item.ItemStack(item).getHoverName();
    }
    public static void teleport(net.minecraft.server.level.ServerPlayer player,net.minecraft.server.level.ServerLevel level,
                                double x,double y,double z,float yaw,float pitch) {
        player.teleportTo(level,x,y,z,java.util.Set.of(),yaw,pitch,true);
    }
}
