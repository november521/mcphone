package com.november.mcphone.feature.chat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 服务端门禁回归：换队后旧队的文字/坐标请求必须被拒，留在原队仍能正常投递。 */
public final class ChatFtbTeamDeliveryTest {
    private static int checks;
    private static void check(boolean ok, String why) {
        checks++;
        if (!ok) throw new AssertionError(why);
    }

    public static final class Rank {
        private final boolean member;
        public Rank(boolean member) { this.member = member; }
        public boolean isMemberOrBetter() { return member; }
    }

    public static final class Team {
        private final UUID id;
        private boolean party = true;
        private final Map<UUID, Rank> ranks = new HashMap<>();
        final List<String> sent = new ArrayList<>();
        public Team(UUID id) { this.id = id; }
        public UUID getId() { return id; }
        public boolean isPartyTeam() { return party; }
        public Rank getRankForPlayer(UUID player) { return ranks.get(player); }
        public void sendMessage(UUID sender, String text) { sent.add(sender + ":" + text); }
    }

    public static final class Manager {
        private final Map<Object, Team> byPlayer = new IdentityHashMap<>();
        public Optional<Team> getTeamForPlayer(Object sender) { return Optional.ofNullable(byPlayer.get(sender)); }
        public void put(Object sender, Team team) { byPlayer.put(sender, team); }
    }

    public static void main(String[] args) {
        UUID senderId = new UUID(0x1111, 0x2222);
        Object sender = new Object();
        UUID teamA = new UUID(0, 0x51), teamB = new UUID(0, 0x52);
        Team starfire = new Team(teamA), crescent = new Team(teamB);
        starfire.ranks.put(senderId, new Rank(true));
        crescent.ranks.put(senderId, new Rank(true));
        Manager manager = new Manager();
        manager.put(sender, crescent);

        // 服务端已换到新月小队，但客户端仍拿着打开星火小队时的队伍 ID。
        check(FtbTeamsBridge.deliver(manager, sender, senderId, teamA, "只发给星火小队的计划")
                        == FtbTeamsBridge.Result.TEAM_CHANGED,
                "换队后旧队文字请求应在服务端被拒绝");
        check(starfire.sent.isEmpty() && crescent.sent.isEmpty(),
                "被拒绝的旧队文字不能进入任何一个队伍历史");

        // 坐标走同一条通道，同样携带打开会话时的队伍 ID。
        check(FtbTeamsBridge.deliver(manager, sender, senderId, teamA, "X: 1, Y: 64, Z: 2")
                        == FtbTeamsBridge.Result.TEAM_CHANGED,
                "换队后旧队坐标请求应在服务端被拒绝");
        check(starfire.sent.isEmpty() && crescent.sent.isEmpty(),
                "被拒绝的旧队坐标不能落到新队");

        // 留在当前的新月小队时，正常文字可以发送。
        check(FtbTeamsBridge.deliver(manager, sender, senderId, teamB, "新月小队集合")
                        == FtbTeamsBridge.Result.OK && crescent.sent.size() == 1,
                "留在新队时携带新队 ID 的文字应正常投递");
        check(starfire.sent.isEmpty() && crescent.sent.get(0).equals(senderId + ":新月小队集合"),
                "消息只进入实际所在的队伍历史");

        // 没有换队时，原队坐标也能正常发送。
        manager.put(sender, starfire);
        check(FtbTeamsBridge.deliver(manager, sender, senderId, teamA, "X: 1, Y: 64, Z: 2")
                        == FtbTeamsBridge.Result.OK && starfire.sent.size() == 1,
                "留在原队时坐标应正常投递到原队");

        // 仍在队里但不再是成员（例如只有受邀/无权身份）时拒绝。
        starfire.ranks.put(senderId, new Rank(false));
        check(FtbTeamsBridge.deliver(manager, sender, senderId, teamA, "没有权限")
                        == FtbTeamsBridge.Result.NO_PERMISSION && starfire.sent.size() == 1,
                "没有成员发言权限时应拒绝且不落历史");

        // 不是组队时也拒绝。
        starfire.ranks.put(senderId, new Rank(true));
        starfire.party = false;
        check(FtbTeamsBridge.deliver(manager, sender, senderId, teamA, "非组队")
                        == FtbTeamsBridge.Result.TEAM_CHANGED && starfire.sent.size() == 1,
                "非组队目标应被拒绝");

        System.out.println("ChatFtbTeamDeliveryTest: " + checks + " checks passed");
    }
}