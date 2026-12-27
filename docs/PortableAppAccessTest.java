package com.november.mcphone.api.server;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.november.mcphone.api.MCphoneApi;
import com.november.mcphone.feature.store.PurchasedApps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Modifier;

/** 工坊通过反射探测完整契约。即使主模组编译正常，任何一处签名漂移都会使入口消失。 */
public final class PortableAppAccessTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static void requireMethod(String name, Class<?>... args) throws ReflectiveOperationException {
        var type = Class.forName("com.november.mcphone.api.server.PortableAppAccess");
        var method = type.getMethod(name, args);
        check(Modifier.isPublic(type.getModifiers()) && Modifier.isStatic(method.getModifiers())
                && method.getReturnType() == boolean.class, name);
    }

    public static void main(String[] args) throws Exception {
        check(MCphoneApi.VERSION >= 8, "API 8");
        requireMethod("isProvidedBy", ResourceLocation.class, String.class);
        requireMethod("hasPurchased", ServerPlayer.class, ResourceLocation.class);
        requireMethod("isDeviceCarried", Player.class, ItemStack.class);

        var id = ResourceLocation.tryParse("mcphone:ender_chest");
        var other = ResourceLocation.tryParse("other:ender_chest");
        check(!PortableAppAccess.isProvidedBy(other, "mcphone_workshop"), "wrong namespace");
        check(!PortableAppAccess.isProvidedBy(id, "other"), "wrong provider");
        check(!PortableAppAccess.isProvidedBy(null, null), "missing app");
        check(!PortableAppAccess.hasPurchased(null, id), "missing player");
        check(!PortableAppAccess.isDeviceCarried(null, null), "missing device");

        // 目录中暂时没有这个 App 也必须保留旧资格，重复购买不能重复记账。
        var saved = JsonParser.parseString("{\"purchased\":[\"mcphone:ender_chest\",\"mcphone_workshop:furnace\"]}");
        var old = PurchasedApps.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow();
        check(old.has(id) && !old.has(other), "old receipt must match the complete id");
        var encoded = PurchasedApps.CODEC.encodeStart(JsonOps.INSTANCE, old.with(id)).result().orElseThrow();
        var restored = PurchasedApps.CODEC.parse(JsonOps.INSTANCE, encoded).result().orElseThrow();
        check(restored.equals(old) && restored.ids().size() == 2, "keep both receipts across saves");
        System.out.println("PortableAppAccessTest passed");
    }
}
