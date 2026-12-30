package com.november.mcphone.feature.chat.net;

import com.november.mcphone.feature.chat.TextBody;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** C2S：发一条 FTB Teams 队伍消息。携带打开会话时的目标队伍 ID，由服务端核验当前队伍与权限。 */
public record SendFtbTeamMessagePacket(UUID team, String text) {
    public SendFtbTeamMessagePacket {
        java.util.Objects.requireNonNull(team);
        java.util.Objects.requireNonNull(text);
    }

    public static void encode(SendFtbTeamMessagePacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.team());
        buf.writeUtf(msg.text(), TextBody.MAX_LENGTH);
    }

    public static SendFtbTeamMessagePacket decode(FriendlyByteBuf buf) {
        return new SendFtbTeamMessagePacket(buf.readUUID(), buf.readUtf(TextBody.MAX_LENGTH));
    }
}