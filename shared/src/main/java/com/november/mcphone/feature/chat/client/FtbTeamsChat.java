package com.november.mcphone.feature.chat.client;

import com.november.mcphone.core.client.AppOptions;
import com.november.mcphone.core.client.ClientConfig;
import com.november.mcphone.feature.chat.ChatMessage;
import com.november.mcphone.feature.chat.MessageBody;
import com.november.mcphone.feature.chat.TextBody;
import com.november.mcphone.platform.ModPresence;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 把 FTB Teams 自带的队伍聊天接到美西螈 App 里。
 *
 * 与 FTB Quests 的联动是同一条路子：FTB Teams 是 All Rights Reserved，这里既没有
 * 编译期依赖，也没有复制它的任何代码或资源，只在运行时通过反射调用它的公开 API
 * 与网络包。没装 FTB Teams、或者它的 API 与预期对不上时，所有入口都安静地退场，
 * 绝不让美西螈或游戏崩掉。
 *
 * 数据只有一个来源：FTB Teams 自己的 ClientTeamManager.selfTeam()。对方的 S2C 包
 * 会更新那个队伍对象里的消息历史，所以每一帧读一遍历史就够了，不需要额外的网络
 * 协议；发送走它自己的 SendMessageMessage。
 */
public final class FtbTeamsChat {
    public static final String MODID = "ftbteams";
    private static final UUID NIL_UUID = new UUID(0L, 0L);
    /** FTB Teams 官方 API 类，1.20.1 / 1.21.1 / 26.1 都在这个包名下。 */
    private static final String API_CLASS = "dev.ftb.mods.ftbteams.api.FTBTeamsAPI";

    private static volatile boolean enabled = true;
    private static Refs refs;
    private static boolean refsFailed;

    private static Object cachedTeam;
    private static int cachedSize = -1;
    private static Object cachedTail;
    private static long cachedTailDate = Long.MIN_VALUE;
    private static List<ChatMessage> cachedMessages = List.of();
    private static ListRow cachedRow;

    private FtbTeamsChat() {}

    /** 列表一行需要的摘要；字段不变时返回同一个对象，让 ChatList 的缓存比较保持稳定。 */
    public record ListRow(UUID teamId, String title, String lastSender, String lastBody, long lastTime, int members) {}

    public static boolean isEnabled() { return enabled; }

    public static void setEnabled(boolean value) {
        if (enabled == value) return;
        enabled = value;
        if (!value) resetTeamCache();
    }

    /** 聊天设置页里的那一行开关：切状态并立刻落盘。 */
    public static void toggleEnabled() {
        boolean value = !enabled;
        enabled = value;
        if (!value) resetTeamCache();
        ClientConfig.saveFtbTeamsChat(value);
    }

    /** 设置 → App 管理器 → 美西螈 的那一行开关。值只存在 ClientConfig 里一份。 */
    public static AppOptions.Toggle appOption() {
        return new AppOptions.Toggle(
                "mcphone.chat.ftbteams",
                "mcphone.gui.on",
                "mcphone.gui.off",
                FtbTeamsChat::isEnabled,
                value -> {
                    // 先让下一帧就用上，再落盘。存盘会绕回 ClientConfig.apply 再设一次
                    // 同样的值——重复但无害，与相机坐标水印同一套路数
                    enabled = value;
                    if (!value) resetTeamCache();
                    ClientConfig.saveFtbTeamsChat(value);
                });
    }

    public static boolean isInstalled() {
        try {
            return ModPresence.isLoaded(MODID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 开关打开、装了 FTB Teams、客户端拿到队伍同步且当前是组队（PARTY）时才有入口。 */
    public static boolean isAvailable() {
        if (!enabled || !isInstalled()) return false;
        Refs r = refs();
        if (r == null) return false;
        Object team = team(r);
        return team != null && callBool(r.teamParty, team);
    }

    public static UUID teamId() {
        if (!enabled) return null;
        Refs r = refs();
        if (r == null) return null;
        Object team = team(r);
        return team == null ? null : idOf(r, team);
    }

    /** 不检查开关，供 PhoneScreen 辨认"上次退出的会话是不是同一支 FTB 队伍"。 */
    public static boolean matchesTeam(UUID candidate) {
        if (candidate == null || !isInstalled()) return false;
        Refs r = refs();
        if (r == null) return false;
        Object team = team(r);
        UUID id = team == null ? null : idOf(r, team);
        return id != null && id.equals(candidate);
    }

    /** 开关打开、仍是同一支组队（PARTY）时，打开着的会话才允许继续。 */
    public static boolean isCurrentTeam(UUID expected) {
        if (expected == null || NIL_UUID.equals(expected) || !enabled || !isInstalled()) return false;
        Refs r = refs();
        if (r == null) return false;
        Object team = team(r);
        if (team == null || !callBool(r.teamParty, team)) return false;
        UUID id = idOf(r, team);
        return expected.equals(id);
    }

    public static String title() {
        Refs r = refs();
        if (r == null) return "";
        Object team = team(r);
        if (team == null) return "";
        Object name = call(r.teamName, team);
        return name instanceof Component component ? component.getString() : "";
    }

    public static int memberCount() {
        Refs r = refs();
        if (r == null) return 0;
        Object team = team(r);
        if (team == null) return 0;
        Object members = call(r.teamMembers, team);
        return members instanceof Set<?> set ? set.size() : 0;
    }

    public static String senderName(UUID sender) {
        if (sender == null) return "";
        if (sender.equals(NIL_UUID)) return Component.translatable("mcphone.chat.ftbteam.system").getString();
        Refs r = refs();
        if (r != null) {
            Object manager = manager(r);
            if (manager != null) {
                Object formatted = call(r.formatName, manager, sender);
                if (formatted instanceof Component component) return component.getString();
            }
        }
        String raw = sender.toString();
        return raw.length() > 8 ? raw.substring(0, 8) : raw;
    }

    /**
     * 当前队伍的消息历史。FTB Teams 每次返回新的不可变包装，所以用队伍对象、
     * 条数和末尾消息的身份/时间判断变化；没变化时返回同一个 List 实例，避免
     * 消息面板每帧重排。
     */
    public static List<ChatMessage> messages() {
        Refs r = refs();
        if (r == null) return List.of();
        Object team = team(r);
        if (team == null) {
            resetTeamCache();
            return List.of();
        }
        Object history = call(r.teamHistory, team);
        if (!(history instanceof List<?> raw)) {
            resetTeamCache();
            return List.of();
        }
        Object tail = raw.isEmpty() ? null : raw.get(raw.size() - 1);
        long tailDate = tail == null ? Long.MIN_VALUE : dateOf(r, tail);
        if (team != cachedTeam || raw.size() != cachedSize || tail != cachedTail || tailDate != cachedTailDate) {
            cachedTeam = team;
            cachedSize = raw.size();
            cachedTail = tail;
            cachedTailDate = tailDate;
            cachedMessages = convert(r, team, raw);
            cachedRow = null;
        }
        return cachedMessages;
    }

    /** 列表行的摘要；不可用或没有可显示内容时返回 null。 */
    public static ListRow listRow() {
        if (!enabled || !isInstalled()) return null;
        Refs r = refs();
        if (r == null) return null;
        Object team = team(r);
        if (team == null || !callBool(r.teamParty, team)) {
            cachedRow = null;
            return null;
        }
        UUID id = idOf(r, team);
        if (id == null) return null;
        List<ChatMessage> list = messages();
        ChatMessage last = list.isEmpty() ? null : list.get(list.size() - 1);
        String title = title();
        int members = memberCount();
        String lastSender = last == null ? "" : senderName(last.sender());
        String lastBody = last != null && last.body() instanceof TextBody text ? text.text() : "";
        long lastTime = last == null ? 0L : last.time();
        if (cachedRow != null && cachedRow.teamId().equals(id) && cachedRow.title().equals(title)
                && cachedRow.members() == members && cachedRow.lastTime() == lastTime
                && cachedRow.lastSender().equals(lastSender) && cachedRow.lastBody().equals(lastBody)) {
            return cachedRow;
        }
        cachedRow = new ListRow(id, title, lastSender, lastBody, lastTime, members);
        return cachedRow;
    }

    /** 只允许发往打开会话时对应的那支队伍，避免换队后把旧草稿误发给新队伍。 */
    public static boolean send(UUID expectedTeam, String text) {
        if (text == null || text.isEmpty() || !isCurrentTeam(expectedTeam)) return false;
        Refs r = refs();
        if (r == null || r.sendCtor == null) return false;
        Object packet;
        try {
            packet = r.sendCtor.newInstance(text);
        } catch (Throwable ignored) {
            return false;
        }
        return sendPacket(packet);
    }

    public static boolean canToggleRedirect() {
        Refs r = refs();
        return enabled && r != null && r.togglePacket != null && r.clientIsChatRedirected != null;
    }

    public static boolean isChatRedirected() {
        Refs r = refs();
        return r != null && r.clientIsChatRedirected != null && callBool(r.clientIsChatRedirected, null);
    }

    public static boolean toggleChatRedirect() {
        Refs r = refs();
        if (!canToggleRedirect()) return false;
        return sendPacket(r.togglePacket);
    }

    /** 断线时清掉反射句柄与所有快照；开关本身是配置，不在这里动。 */
    public static void clear() {
        refs = null;
        refsFailed = false;
        resetTeamCache();
    }

    private static void resetTeamCache() {
        cachedTeam = null;
        cachedSize = -1;
        cachedTail = null;
        cachedTailDate = Long.MIN_VALUE;
        cachedMessages = List.of();
        cachedRow = null;
    }

    private static List<ChatMessage> convert(Refs r, Object team, List<?> raw) {
        UUID teamId = idOf(r, team);
        String prefix = teamId == null ? "" : teamId.toString();
        List<ChatMessage> out = new ArrayList<>(raw.size());
        for (int i = 0; i < raw.size(); i++) {
            Object message = raw.get(i);
            if (message == null) continue;
            UUID sender = call(r.messageSender, message) instanceof UUID value ? value : NIL_UUID;
            long date = dateOf(r, message);
            Object textObj = call(r.messageText, message);
            String plain = textObj instanceof Component component ? component.getString() : "";
            UUID id = UUID.nameUUIDFromBytes((prefix + ":" + i + ":" + date + ":" + sender + ":" + plain)
                    .getBytes(StandardCharsets.UTF_8));
            MessageBody body = new TextBody(plain);
            out.add(new ChatMessage(id, sender, date, body));
        }
        return List.copyOf(out);
    }

    private static long dateOf(Refs r, Object message) {
        Object value = call(r.messageDate, message);
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static UUID idOf(Refs r, Object team) {
        return call(r.teamId, team) instanceof UUID value ? value : null;
    }

    private static Object manager(Refs r) {
        Object api = call(r.api, null);
        if (api == null || !callBool(r.isClientManagerLoaded, api)) return null;
        Object manager = call(r.getClientManager, api);
        if (manager == null || !callBool(r.managerValid, manager)) return null;
        return manager;
    }

    private static Object team(Refs r) {
        Object manager = manager(r);
        return manager == null ? null : call(r.selfTeam, manager);
    }

    private static boolean sendPacket(Object packet) {
        // 1.20.1：网络包继承 BaseC2SMessage，实例方法 sendToServer()
        try {
            Method instance = packet.getClass().getMethod("sendToServer");
            if (instance.getParameterCount() == 0) {
                instance.invoke(packet);
                return true;
            }
        } catch (Throwable ignored) {}
        // 1.21.1：Architectury 的 NetworkManager.sendToServer(packet)
        if (invokeStaticSender("dev.architectury.networking.NetworkManager", "sendToServer", packet)) return true;
        // 26.1：FTB Library 的 Play2ServerNetworking.send(payload)
        return invokeStaticSender("dev.ftb.mods.ftblibrary.platform.network.Play2ServerNetworking", "send", packet);
    }

    private static boolean invokeStaticSender(String className, String methodName, Object packet) {
        try {
            for (Method method : Class.forName(className).getMethods()) {
                if (!method.getName().equals(methodName) || method.getParameterCount() != 1) continue;
                if (!method.getParameterTypes()[0].isInstance(packet)) continue;
                method.invoke(null, packet);
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static Refs refs() {
        if (refsFailed) return null;
        if (refs == null) {
            refs = Refs.build();
            if (refs == null) refsFailed = true;
        }
        return refs;
    }

    private static Object call(Method method, Object target, Object... args) {
        if (method == null) return null;
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean callBool(Method method, Object target, Object... args) {
        return Boolean.TRUE.equals(call(method, target, args));
    }

    /** 一次性把要用的类与方法查好；FTB Teams 缺哪一块就整体不可用，安静退场。 */
    private static final class Refs {
        final Method api;
        final Method isClientManagerLoaded;
        final Method getClientManager;
        final Method managerValid;
        final Method selfTeam;
        final Method formatName;
        final Method teamId;
        final Method teamName;
        final Method teamParty;
        final Method teamMembers;
        final Method teamHistory;
        final Method messageSender;
        final Method messageDate;
        final Method messageText;
        final Constructor<?> sendCtor;
        final Method clientIsChatRedirected;
        final Object togglePacket;

        private Refs(Method api, Method isClientManagerLoaded, Method getClientManager, Method managerValid,
                     Method selfTeam, Method formatName, Method teamId, Method teamName, Method teamParty,
                     Method teamMembers, Method teamHistory, Method messageSender, Method messageDate,
                     Method messageText, Constructor<?> sendCtor, Method clientIsChatRedirected,
                     Object togglePacket) {
            this.api = api;
            this.isClientManagerLoaded = isClientManagerLoaded;
            this.getClientManager = getClientManager;
            this.managerValid = managerValid;
            this.selfTeam = selfTeam;
            this.formatName = formatName;
            this.teamId = teamId;
            this.teamName = teamName;
            this.teamParty = teamParty;
            this.teamMembers = teamMembers;
            this.teamHistory = teamHistory;
            this.messageSender = messageSender;
            this.messageDate = messageDate;
            this.messageText = messageText;
            this.sendCtor = sendCtor;
            this.clientIsChatRedirected = clientIsChatRedirected;
            this.togglePacket = togglePacket;
        }

        static Refs build() {
            try {
                Class<?> apiClass = Class.forName(API_CLASS);
                Method api = apiClass.getMethod("api");
                Class<?> apiType = api.getReturnType();
                Method isLoaded = apiType.getMethod("isClientManagerLoaded");
                Method getManager = apiType.getMethod("getClientManager");
                Class<?> managerType = getManager.getReturnType();
                Method valid = managerType.getMethod("isValid");
                Method self = managerType.getMethod("selfTeam");
                Method format = managerType.getMethod("formatName", UUID.class);
                Class<?> teamType = Class.forName("dev.ftb.mods.ftbteams.api.Team");
                Method teamId = teamType.getMethod("getId");
                Method teamName = teamType.getMethod("getName");
                Method teamParty = teamType.getMethod("isPartyTeam");
                Method teamMembers = teamType.getMethod("getMembers");
                Method teamHistory = teamType.getMethod("getMessageHistory");
                Class<?> messageType = Class.forName("dev.ftb.mods.ftbteams.api.TeamMessage");
                Method sender = messageType.getMethod("sender");
                Method date = messageType.getMethod("date");
                Method text = messageType.getMethod("text");

                Constructor<?> sendCtor = null;
                try {
                    sendCtor = Class.forName("dev.ftb.mods.ftbteams.net.SendMessageMessage").getConstructor(String.class);
                } catch (Throwable ignored) {}

                Method redirect = null;
                Object toggle = null;
                try {
                    redirect = Class.forName("dev.ftb.mods.ftbteams.client.FTBTeamsClient").getMethod("isChatRedirected");
                    toggle = Class.forName("dev.ftb.mods.ftbteams.net.ToggleChatRedirectionMessage")
                            .getField("INSTANCE").get(null);
                } catch (Throwable ignored) {
                    redirect = null;
                    toggle = null;
                }
                return new Refs(api, isLoaded, getManager, valid, self, format, teamId, teamName, teamParty,
                        teamMembers, teamHistory, sender, date, text, sendCtor, redirect, toggle);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }
}