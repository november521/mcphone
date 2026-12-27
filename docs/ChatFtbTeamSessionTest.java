package com.november.mcphone.feature.chat.client;

import com.november.mcphone.core.PhoneLocation;
import com.november.mcphone.core.client.PhoneScreen;
import com.november.mcphone.core.client.PhoneSession;
import com.november.mcphone.feature.chat.ChatMessage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;

/** Review 复测的两个场景：旧队伍草稿不得发给新队伍；发送失败保留草稿；队伍会话恢复带标记。 */
public final class ChatFtbTeamSessionTest {
    private static int checks;
    private static void check(boolean ok, String why) {
        checks++;
        if (!ok) throw new AssertionError(why);
    }
    private static Object field(Object owner, String name) throws Exception {
        var f = owner.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(owner);
    }
    private static void open(ChatConversation conversation, ChatConversationChannel channel) throws Exception {
        var m = ChatConversation.class.getDeclaredMethod("open", ChatConversationChannel.class);
        m.setAccessible(true); m.invoke(conversation, channel);
    }
    private static EditBox input(ChatComposer composer) throws Exception {
        var box = com.november.mcphone.test.TestEditBoxFactory.create(new TestFont(), 0, 0, 100, 9, Component.empty());
        var bind = ChatComposer.class.getDeclaredMethod("bindInput", EditBox.class);
        bind.setAccessible(true); bind.invoke(composer, box);
        return box;
    }
    private static final class TestFont extends com.november.mcphone.test.TestFontBase {
        private final StringSplitter splitter = new StringSplitter((cp, style) -> 6);
        @Override public StringSplitter getSplitter() { return splitter; }
        @Override public int width(String text) { return (int)Math.ceil(splitter.stringWidth(text)); }
        @Override public int width(FormattedText text) { return (int)Math.ceil(splitter.stringWidth(text)); }
        @Override public int width(FormattedCharSequence text) { return (int)Math.ceil(splitter.stringWidth(text)); }
        @Override public String plainSubstrByWidth(String text, int width) { return splitter.plainHeadByWidth(text, width, Style.EMPTY); }
        @Override public String plainSubstrByWidth(String text, int width, boolean tail) {
            return tail ? splitter.plainTailByWidth(text, width, Style.EMPTY) : plainSubstrByWidth(text, width);
        }
    }
    /** 模拟 FTB Teams 队伍频道：可按队伍状态失效，也可模拟发送失败。 */
    private static final class Channel implements ChatConversationChannel {
        private final UUID target;
        private final boolean group;
        boolean available = true, succeed = true;
        int sends;
        Channel(UUID target, boolean group) { this.target = target; this.group = group; }
        public UUID target() { return target; }
        public boolean group() { return group; }
        @Override public boolean ftbTeam() { return group; }
        @Override public boolean available() { return available; }
        public void open() {}
        public void close() {}
        public List<ChatMessage> messages() { return List.of(); }
        public String title() { return "队伍"; }
        public String senderName(ChatMessage message) { return "Sender"; }
        public boolean send(String text, Optional<UUID> reply, Optional<UUID> ticket) { sends++; return succeed; }
        public void refresh() {}
        public void read() {}
        public void delete(UUID message, UUID request) {}
        public void cancelDelete(UUID request) {}
        public Receipt receipt() { return null; }
    }
    public static void main(String[] args) throws Exception {
        UUID teamA = new UUID(0, 0x51), teamB = new UUID(0, 0x52);

        // 场景 1：打开的是星火小队，输入草稿后换队；旧会话失效，回车和坐标都不能发到新队伍。
        var oldChannel = new Channel(teamA, true);
        var conversation = new ChatConversation();
        open(conversation, oldChannel);
        var composer = (ChatComposer)field(conversation, "composer");
        var box = input(composer);
        composer.sendGuard(() -> true);
        box.setValue("只发给星火小队的计划");

        oldChannel.available = false; // 服务端换队后，原队伍 ID 与当前队伍不再一致
        check(!conversation.channelAvailable(), "换队后原队伍会话应报告失效，让 PhoneScreen 返回聊天列表");
        conversation.keyPressed(257, 0, 0);
        check(oldChannel.sends == 0, "换队后回车不能把旧草稿发给新队伍");
        check(box.getValue().equals("只发给星火小队的计划"), "换队导致发送中止时先保留草稿，由会话关闭统一清理");
        conversation.sendLocation(new BlockPos(1, 64, 2));
        check(oldChannel.sends == 0, "换队后点击坐标也不能发到新队伍");

        // 新队伍打开新会话时不会继承旧草稿。
        open(conversation, new Channel(teamB, true));
        check(box.getValue().isEmpty(), "新队伍会话不继承旧队伍草稿");

        // 明确发送失败：不清空输入框，玩家可重试；成功后照常清空。
        var failing = new Channel(teamA, true);
        failing.succeed = false;
        var retry = new ChatConversation();
        open(retry, failing);
        var retryComposer = (ChatComposer)field(retry, "composer");
        var retryBox = input(retryComposer);
        retryComposer.sendGuard(() -> true);
        retryBox.setValue("重试我");
        retry.keyPressed(257, 0, 0);
        check(failing.sends == 1 && retryBox.getValue().equals("重试我"), "明确发送失败时保留草稿");
        failing.succeed = true;
        retry.keyPressed(257, 0, 0);
        check(failing.sends == 2 && retryBox.getValue().isEmpty(), "重试发送成功后清空已发送草稿");

        // 真实 FtbTeam 频道在没有可用队伍/开关关闭时同样失效且不清草稿。
        var actual = new ChatConversation();
        actual.openFtbTeam();
        var actualComposer = (ChatComposer)field(actual, "composer");
        var actualBox = input(actualComposer);
        actualComposer.sendGuard(() -> true);
        actualBox.setValue("留给旧队伍的计划");
        check(actual.isFtbTeam() && !actual.channelAvailable(), "没有可用 FTB 队伍时队伍会话应失效");
        actual.keyPressed(257, 0, 0);
        check(actualBox.getValue().equals("留给旧队伍的计划"), "FTB 队伍会话不可用时发送失败仍保留草稿");

        // 场景 2：续开记录必须记住这是 FTB 队伍会话，恢复时才能重新核验开关与队伍。
        PhoneLocation phone = new PhoneLocation.InHand(InteractionHand.MAIN_HAND);
        PhoneSession.clearAll();
        PhoneSession.save(phone, PhoneScreen.Mode.CHAT_GROUP_CONVERSATION, teamA, true);
        check(PhoneSession.resumeFtbTeam(phone) && teamA.equals(PhoneSession.resumePeer(phone)),
                "FTB 队伍会话关机时应记住队伍身份");
        PhoneSession.save(phone, PhoneScreen.Mode.CHAT_GROUP_CONVERSATION, teamA, false);
        check(!PhoneSession.resumeFtbTeam(phone), "普通群聊不标记为 FTB 队伍会话");
        PhoneSession.save(phone, PhoneScreen.Mode.CHAT_CONVERSATION, teamA, true);
        check(!PhoneSession.resumeFtbTeam(phone), "私聊不标记为 FTB 队伍会话");
        PhoneSession.clearAll();

        System.out.println("ChatFtbTeamSessionTest: " + checks + " checks passed");
    }
}