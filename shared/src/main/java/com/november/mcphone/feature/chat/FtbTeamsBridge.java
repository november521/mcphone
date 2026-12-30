package com.november.mcphone.feature.chat;

import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

/**
 * 服务端 FTB Teams 队伍聊天的投递门禁。
 *
 * <p>客户端发来的只是「打开会话时的队伍 ID + 文本」，这里在真正投递前重新向
 * FTB Teams 询问发件人的当前队伍，并确认他仍是该队伍的成员；不一致就拒绝，
 * 避免换队同步到达前的旧草稿或坐标落到新队伍里。
 *
 * <p>与客户端 {@code FtbTeamsChat} 一样只用反射调用公开 API，不引入编译期依赖，
 * 也不复制 FTB Teams 的代码或资源。没装或 API 对不上时安静返回不可用。
 */
public final class FtbTeamsBridge {
    public enum Result { OK, TEAM_CHANGED, NO_PERMISSION, UNAVAILABLE }
    private static final String API_CLASS = "dev.ftb.mods.ftbteams.api.FTBTeamsAPI";

    private FtbTeamsBridge() {}

    /** 服务端真正投递前调用；返回 OK 时消息才进入 FTB Teams 的队伍历史并同步给成员。 */
    public static Result deliver(ServerPlayer sender, UUID expectedTeam, String text) {
        if (sender == null) return Result.UNAVAILABLE;
        Object manager;
        try {
            Class<?> apiClass = Class.forName(API_CLASS);
            Object api = apiClass.getMethod("api").invoke(null);
            if (api == null || !Boolean.TRUE.equals(invoke(api, "isManagerLoaded"))) return Result.UNAVAILABLE;
            manager = invoke(api, "getManager");
        } catch (Throwable ignored) {
            return Result.UNAVAILABLE;
        }
        return deliver(manager, sender, sender.getUUID(), expectedTeam, text);
    }

    /** 供无服务端环境的回归测试直接验证目标队伍与权限校验。 */
    static Result deliver(Object manager, Object sender, UUID senderId, UUID expectedTeam, String text) {
        if (manager == null || sender == null || senderId == null || expectedTeam == null
                || text == null || text.isEmpty()) return Result.TEAM_CHANGED;
        Object team = currentTeam(manager, sender);
        if (team == null || !Boolean.TRUE.equals(invoke(team, "isPartyTeam"))) return Result.TEAM_CHANGED;
        if (!expectedTeam.equals(invoke(team, "getId"))) return Result.TEAM_CHANGED;
        Object rank = invoke(team, "getRankForPlayer", senderId);
        if (rank == null || !Boolean.TRUE.equals(invoke(rank, "isMemberOrBetter"))) return Result.NO_PERMISSION;
        return send(team, senderId, text) ? Result.OK : Result.UNAVAILABLE;
    }

    private static Object currentTeam(Object manager, Object sender) {
        Object value = invoke(manager, "getTeamForPlayer", sender);
        return value instanceof Optional<?> optional ? optional.orElse(null) : null;
    }

    private static boolean send(Object team, UUID senderId, String text) {
        Method method = findMethod(team, "sendMessage", senderId, text);
        if (method == null) return false;
        try {
            method.invoke(team, senderId, text);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object invoke(Object target, String name, Object... args) {
        Method method = findMethod(target, name, args);
        if (method == null) return null;
        try {
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findMethod(Object target, String name, Object... args) {
        if (target == null) return null;
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != args.length) continue;
            Class<?>[] parameterTypes = method.getParameterTypes();
            boolean matches = true;
            for (int i = 0; i < args.length; i++) {
                if (args[i] != null && !wrap(parameterTypes[i]).isInstance(args[i])) {
                    matches = false;
                    break;
                }
            }
            if (matches) return method;
        }
        return null;
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == boolean.class) return Boolean.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == byte.class) return Byte.class;
        if (type == short.class) return Short.class;
        if (type == char.class) return Character.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        return type;
    }
}