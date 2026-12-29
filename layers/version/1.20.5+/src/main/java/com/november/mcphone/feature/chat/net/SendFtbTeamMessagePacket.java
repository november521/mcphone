package com.november.mcphone.feature.chat.net;

import com.november.mcphone.MCphone;
import com.november.mcphone.feature.chat.TextBody;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** C2S：发一条 FTB Teams 队伍消息。携带打开会话时的目标队伍 ID，由服务端核验当前队伍与权限。 */
public record SendFtbTeamMessagePacket(UUID team, String text) implements CustomPacketPayload {
    public SendFtbTeamMessagePacket {
        java.util.Objects.requireNonNull(team);
        java.util.Objects.requireNonNull(text);
    }

    public static final CustomPacketPayload.Type<SendFtbTeamMessagePacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(MCphone.MODID, "send_ftb_team_message"));

    public static final StreamCodec<ByteBuf, SendFtbTeamMessagePacket> STREAM_CODEC =
            new StreamCodec<>() {
                public SendFtbTeamMessagePacket decode(ByteBuf raw) {
                    var b = new net.minecraft.network.FriendlyByteBuf(raw);
                    return new SendFtbTeamMessagePacket(b.readUUID(), b.readUtf(TextBody.MAX_LENGTH));
                }
                public void encode(ByteBuf raw, SendFtbTeamMessagePacket value) {
                    var b = new net.minecraft.network.FriendlyByteBuf(raw);
                    b.writeUUID(value.team());
                    b.writeUtf(value.text(), TextBody.MAX_LENGTH);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}