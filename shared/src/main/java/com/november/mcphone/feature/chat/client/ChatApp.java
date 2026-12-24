package com.november.mcphone.feature.chat.client;

import com.november.mcphone.api.client.app.RequiredMod;
import com.november.mcphone.core.client.AppOptions;
import com.november.mcphone.core.client.PhoneApp;
import com.november.mcphone.core.client.PhoneScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 美西螈 App：联系人与消息合在一起。数据全在服务端，本地只有 ChatClientCache 的快照。
 * 显示名走翻译键 mcphone.app.chat；构造函数里的 "chat" 是 id，同时钉住贴图路径、
 * SPI 注册与安装记录，改了会让老玩家图标变空白、App 从主屏消失——不许统一。
 * 贴图: assets/mcphone/textures/app/chat.png (20×20)
 */
public final class ChatApp extends PhoneApp {

    public ChatApp() {
        super("chat");
        AppOptions.register(getId(), FtbTeamsChat.appOption());
    }

    /** 装了 FTB Teams 时多出来的「队伍聊天」入口；没装也不影响美西螈本身。 */
    @Override
    public List<RequiredMod> companionMods() {
        return List.of(new RequiredMod(FtbTeamsChat.MODID,
                Component.translatable("mcphone.compat.ftbteams").getString()));
    }

    /** 未读总数走 {@link ChatBadge}：主屏得自己拉摘要，未读数没有推送 */
    @Override
    public int getBadgeCount() {
        return ChatBadge.unreadCount();
    }

    @Override
    public void onPress() {
        if (Minecraft.getInstance().screen instanceof PhoneScreen ps) {
            ps.navigateTo(PhoneScreen.Mode.CHAT);
        }
    }
}
