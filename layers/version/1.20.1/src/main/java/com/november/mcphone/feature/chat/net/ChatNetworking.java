package com.november.mcphone.feature.chat.net;

import com.november.mcphone.feature.chat.ChatImage;
import com.november.mcphone.feature.chat.ChatImageStore;
import com.november.mcphone.feature.chat.ConversationKey;
import com.november.mcphone.feature.chat.ChatImageUploads;
import com.november.mcphone.feature.chat.ChatDelivery;
import com.november.mcphone.feature.chat.ChatMessage;
import com.november.mcphone.feature.chat.ChatService;
import com.november.mcphone.feature.chat.ChatMessageDeletionService;
import com.november.mcphone.feature.chat.ChatDeletionResult;
import com.november.mcphone.feature.chat.ChatOutcome;
import com.november.mcphone.feature.chat.FtbTeamsBridge;
import com.november.mcphone.feature.chat.ImageOutcome;
import com.november.mcphone.feature.chat.TeleportService;
import com.november.mcphone.core.net.RequestThrottle;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.november.mcphone.core.net.MCphoneNetwork;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 聊天相关网络包的注册与处理，只做传输层的事；业务规则在 {@link ChatService}。 */
public final class ChatNetworking {

    private ChatNetworking() {}

    /** 由 NetworkHandler.register 调用 */
    public static void register() {
        // 共享代码（PhoneChat）发私信也走这一步推送，见 ChatDelivery
        ChatDelivery.install((player, peer, message) ->
                MCphoneNetwork.sendToPlayer(player, new NewMessagePacket(peer, message)));

        MCphoneNetwork.registerToServer(
                RequestConversationsPacket.class,
                RequestConversationsPacket::encode,
                RequestConversationsPacket::decode,
                ChatNetworking::handleRequestConversations
        );

        MCphoneNetwork.registerToClient(
                SyncConversationsPacket.class,
                SyncConversationsPacket::encode,
                SyncConversationsPacket::decode,
                ChatNetworking::handleSyncConversations
        );

        MCphoneNetwork.registerToServer(
                RequestMessagesPacket.class,
                RequestMessagesPacket::encode,
                RequestMessagesPacket::decode,
                ChatNetworking::handleRequestMessages
        );

        MCphoneNetwork.registerToClient(
                SyncMessagesPacket.class,
                SyncMessagesPacket::encode,
                SyncMessagesPacket::decode,
                ChatNetworking::handleSyncMessages
        );

        MCphoneNetwork.registerToServer(DeleteChatMessagePacket.class, DeleteChatMessagePacket::encode,
                DeleteChatMessagePacket::decode, ChatNetworking::handleDeleteMessage);
        MCphoneNetwork.registerToClient(ChatMessageDeleteResultPacket.class, ChatMessageDeleteResultPacket::encode,
                ChatMessageDeleteResultPacket::decode, ChatNetworking::handleDeleteResult);

        MCphoneNetwork.registerToServer(
                MarkReadPacket.class,
                MarkReadPacket::encode,
                MarkReadPacket::decode,
                ChatNetworking::handleMarkRead
        );

        MCphoneNetwork.registerToServer(
                SendChatMessagePacket.class,
                SendChatMessagePacket::encode,
                SendChatMessagePacket::decode,
                ChatNetworking::handleSendMessage
        );

        MCphoneNetwork.registerToClient(
                NewMessagePacket.class,
                NewMessagePacket::encode,
                NewMessagePacket::decode,
                ChatNetworking::handleNewMessage
        );

        MCphoneNetwork.registerToServer(
                SendChatImagePacket.class,
                SendChatImagePacket::encode,
                SendChatImagePacket::decode,
                ChatNetworking::handleSendImage
        );

        MCphoneNetwork.registerToServer(
                RequestChatImagePacket.class,
                RequestChatImagePacket::encode,
                RequestChatImagePacket::decode,
                ChatNetworking::handleRequestImage
        );

        MCphoneNetwork.registerToClient(
                ChatImageDataPacket.class,
                ChatImageDataPacket::encode,
                ChatImageDataPacket::decode,
                ChatNetworking::handleImageData
        );

        MCphoneNetwork.registerToServer(
                RequestOnlinePlayersPacket.class,
                RequestOnlinePlayersPacket::encode,
                RequestOnlinePlayersPacket::decode,
                ChatNetworking::handleRequestOnlinePlayers
        );

        MCphoneNetwork.registerToClient(
                SyncOnlinePlayersPacket.class,
                SyncOnlinePlayersPacket::encode,
                SyncOnlinePlayersPacket::decode,
                ChatNetworking::handleSyncOnlinePlayers
        );

        MCphoneNetwork.registerToServer(
                FriendRequestPacket.class,
                FriendRequestPacket::encode,
                FriendRequestPacket::decode,
                ChatNetworking::handleFriendRequest
        );

        MCphoneNetwork.registerToServer(
                RespondFriendRequestPacket.class,
                RespondFriendRequestPacket::encode,
                RespondFriendRequestPacket::decode,
                ChatNetworking::handleRespondFriendRequest
        );

        MCphoneNetwork.registerToServer(
                RemoveFriendPacket.class,
                RemoveFriendPacket::encode,
                RemoveFriendPacket::decode,
                ChatNetworking::handleRemoveFriend
        );

        MCphoneNetwork.registerToServer(
                TeleportToFriendPacket.class,
                TeleportToFriendPacket::encode,
                TeleportToFriendPacket::decode,
                ChatNetworking::handleTeleportToFriend
        );
    }

    /** 追加在 NetworkHandler 注册末尾，避免改变旧包的序号。 */
    public static void registerFtbTeam() {
        MCphoneNetwork.registerToServer(
                SendFtbTeamMessagePacket.class,
                SendFtbTeamMessagePacket::encode,
                SendFtbTeamMessagePacket::decode,
                ChatNetworking::handleSendFtbTeamMessage
        );
    }

    /** 读操作故意不校验手机：只是读自己的数据，加检查只会在玩家边走边收消息时误伤 */
    private static void handleRequestConversations(RequestConversationsPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.CONVERSATIONS)) return;

        List<ConversationSummary> conversations = ChatService.buildConversations(player);
        MCphoneNetwork.sendToPlayer(player, new SyncConversationsPacket(conversations));
    }

    /** 顺带标已读：玩家看到了，未读数就该清零 */
    private static void handleRequestMessages(RequestMessagesPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.MESSAGES)) return;

        List<ChatMessage> messages = ChatService.getMessages(player, packet.peer());
        ChatService.markRead(player, packet.peer());
        MCphoneNetwork.sendToPlayer(player, new SyncMessagesPacket(packet.peer(), messages));
    }

    /** 删除成功先同步权威快照，再确认操作；限流失败也回结果，不让界面永久等待。 */
    private static void handleDeleteMessage(DeleteChatMessagePacket packet, ServerPlayer player) {
        var result = RequestThrottle.allow(player, RequestThrottle.Kind.CHAT_DELETE)
                ? ChatMessageDeletionService.delete(player, packet.peer(), packet.messageId())
                : ChatDeletionResult.BUSY;
        if (result == ChatDeletionResult.OK) {
            MCphoneNetwork.sendToPlayer(player, new SyncMessagesPacket(packet.peer(), ChatService.getMessages(player, packet.peer())));
            MCphoneNetwork.sendToPlayer(player, new SyncConversationsPacket(ChatService.buildConversations(player)));
        }
        MCphoneNetwork.sendToPlayer(player, new ChatMessageDeleteResultPacket(packet.peer(), packet.messageId(), packet.requestId(), result));
    }

    private static void handleDeleteResult(ChatMessageDeleteResultPacket packet) {
        ChatClientCache.onDeleteResult(packet.peer(), packet.messageId(), packet.requestId(), packet.result());
    }

    /** 不回包：未读数随下一轮会话列表下发。不校验好友：写的只是自己的已读进度，构不成滥用 */
    private static void handleMarkRead(MarkReadPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.MARK_READ)) return;
        ChatService.markRead(player, packet.peer());
    }

    /**
     * 校验没过时静默丢弃：能触发的只有伪造客户端。
     * 发件人也要收到回声才显示自己那条——客户端不做乐观插入，免得被丢弃的消息留在界面上。
     */
    private static void handleSendMessage(SendChatMessagePacket packet, ServerPlayer sender) {
        ChatDelivery.sendText(sender,packet.target(),packet.text(),packet.reply(),packet.ticket());
    }

    /** FTB Teams 队伍消息在服务端按打开会话时的队伍 ID 复核当前队伍与成员权限。 */
    private static void handleSendFtbTeamMessage(SendFtbTeamMessagePacket packet, ServerPlayer sender) {
        if (FtbTeamsBridge.deliver(sender, packet.team(), packet.text()) == FtbTeamsBridge.Result.OK) return;
        com.november.mcphone.platform.PlayerAccess.message(sender,
                Component.translatable("mcphone.chat.ftbteam.send_rejected"), true);
    }

    /**
     * 收一张图的一片。拼齐了才有事发生，见 {@link ChatImageUploads}。
     *
     * 配置、手机、好友关系与总大小每片都重查；只有频率额度在第一片消耗一次。
     */
    private static void handleSendImage(SendChatImagePacket packet, ServerPlayer sender) {
        ImageOutcome gate = ChatService.maySendImage(sender, packet.target());
        if (gate != ImageOutcome.OK) {
            tell(sender, gate);
            return;
        }
        if (packet.chunkCount() > ChatImage.maxChunks()) {
            tell(sender, ImageOutcome.TOO_BIG);
            return;
        }
        if (packet.chunkIndex() == 0) {
            if (!RequestThrottle.allow(sender, RequestThrottle.Kind.CHAT_IMAGE)) {
                tell(sender, ImageOutcome.TOO_FAST);
                return;
            }
        }

        ChatImageUploads.Assembled upload = ChatImageUploads.accept(
                sender, packet.target(), packet.width(), packet.height(),
                packet.frames(), packet.frameMs(),
                packet.chunkIndex(), packet.chunkCount(), packet.chunk());
        if (upload == null) return;

        // 服务端不解码图片，但也不能一个字节都不看就转发给别人的解码器
        if (!ChatImageStore.looksLikePng(upload.png())) {
            tell(sender, ImageOutcome.BROKEN);
            return;
        }

        storeAndDeliver(sender, upload);
    }

    /**
     * 写盘在后台线程，落消息回到主线程。
     *
     * 写一张几十 KB 的文件在空闲的机器上是零点几毫秒，在一台正忙着的服务器上不是——
     * 而这条路是玩家点一下就走一遍的。主线程卡一下，全服都看得见。
     */
    private static void storeAndDeliver(ServerPlayer sender, ChatImageUploads.Assembled upload) {
        MinecraftServer server = sender.server;

        Util.backgroundExecutor().execute(() -> {
            // 按内容 + 会话算 id：同一张表情反复发只存一份，见 ChatImageStore.write
            UUID imageId = ChatImageStore.write(server,
                    ConversationKey.of(sender.getUUID(), upload.target()), upload.png());

            server.execute(() -> {
                if (imageId == null) {
                    tell(sender, ImageOutcome.STORE_FAILED);
                    return;
                }

                ChatMessage message = ChatService.sendImage(sender, upload.target(),
                        imageId, upload.width(), upload.height(),
                        upload.frames(), upload.frameMs());
                if (message == null) {
                    // 写盘这一会儿工夫里关系变了（解除好友、手机丢了）：把刚落地的那张图收回去，
                    // 否则它就是一张永远没有消息认领的孤儿。走"没人认领才删"那条——
                    // 同一张图先前可能已经发过一次，那次的消息还在
                    ChatService.deleteImageIfUnreferenced(server,
                            sender.getUUID(), upload.target(), imageId);
                    return;
                }

                // 与文本消息同一条路：发件人也靠回声显示自己那条
                ChatDelivery.deliver(sender, upload.target(), message);
            });
        });
    }

    /**
     * 把要的那几张图发回去。校验在主线程（要翻聊天记录），读盘挪到后台，发包再回主线程。
     *
     * 要不到的（不是好友、这张图不在你们的记录里）静默丢弃：正常客户端只会问它自己
     * 刚收到的那些 id，问了别的说明客户端被改过，回一句只是帮它试探。
     */
    private static void handleRequestImage(RequestChatImagePacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.CHAT_IMAGE_DATA)) return;

        List<UUID> allowed = new ArrayList<>();
        java.util.Set<UUID> unique = new java.util.HashSet<>();
        for (UUID id : packet.images()) {
            if (unique.add(id) && ChatService.mayReadImage(player, packet.peer(), id)) allowed.add(id);
        }
        if (allowed.isEmpty()) return;

        MinecraftServer server = player.server;
        Util.backgroundExecutor().execute(() -> {
            int responseBytes = 0;
            for (UUID id : allowed) {
                byte[] data = ChatImageStore.read(server, id);
                if (data != null && responseBytes + data.length > ChatImage.maxBytes()) break;
                if (data != null) responseBytes += data.length;
                ChatImageDataPacket reply = data == null
                        ? ChatImageDataPacket.gone(id)
                        : new ChatImageDataPacket(id, data);
                server.execute(() -> {
                    // 读盘期间他可能已经下线，发给一条死连接没有意义
                    if (!player.hasDisconnected()) MCphoneNetwork.sendToPlayer(player, reply);
                });
            }
        });
    }

    private static void handleRequestOnlinePlayers(RequestOnlinePlayersPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.ONLINE_PLAYERS)) return;

        MCphoneNetwork.sendToPlayer(player, buildOnlinePlayersPacket(player));
    }

    /** 成功与否都回发最新状态，失败时界面不会显示成功的假象 */
    private static void handleFriendRequest(FriendRequestPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.FRIEND_ACTION)) return;
        tell(player, ChatService.sendFriendRequest(player, packet.target()));
        replyState(player);
    }

    private static void handleRespondFriendRequest(RespondFriendRequestPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.FRIEND_ACTION)) return;
        tell(player, ChatService.respondFriendRequest(
                player, packet.requester(), packet.accept()));
        replyState(player);
    }

    /** 把"为什么没成"发到动作栏；说什么由结果自己决定（见 {@link ChatOutcome}），这里只管送达 */
    private static void tell(ServerPlayer player, ChatOutcome outcome) {
        Component message = outcome.message();
        if (message == null) return;

        player.displayClientMessage(message, true);
    }

    private static void handleRemoveFriend(RemoveFriendPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.FRIEND_ACTION)) return;
        ChatService.removeFriend(player, packet.target());
        replyState(player);
    }

    /** 不回发列表：客户端点下按钮的同一帧就关机了，没有界面会读它 */
    private static void handleTeleportToFriend(TeleportToFriendPacket packet, ServerPlayer player) {
        if (!RequestThrottle.allow(player, RequestThrottle.Kind.TELEPORT)) return;

        tell(player, TeleportService.teleportToFriend(player, packet.target()));
    }

    /** 关系变化后统一回发两份列表，抽出来免得漏发其中一份 */
    private static void replyState(ServerPlayer player) {
        MCphoneNetwork.sendToPlayer(player, buildOnlinePlayersPacket(player));
        MCphoneNetwork.sendToPlayer(player,
                new SyncConversationsPacket(ChatService.buildConversations(player)));
    }

    /** 截断到上限，并带上真实总数供界面提示 */
    private static SyncOnlinePlayersPacket buildOnlinePlayersPacket(ServerPlayer player) {
        return new SyncOnlinePlayersPacket(
                ChatService.listOnlinePlayers(player, SyncOnlinePlayersPacket.MAX_PLAYERS),
                ChatService.countOnlineExcludingSelf(player));
    }

    private static void handleSyncConversations(SyncConversationsPacket packet) {
        ChatClientCache.setConversations(packet.conversations());
    }

    private static void handleSyncMessages(SyncMessagesPacket packet) {
        ChatClientCache.setMessages(packet.peer(), packet.messages());
    }

    private static void handleNewMessage(NewMessagePacket packet) {
        ChatClientCache.onNewMessage(packet.peer(), packet.message());
    }

    private static void handleImageData(ChatImageDataPacket packet) {
        ChatClientCache.onImageData(packet.image(), packet.data());
    }

    private static void handleSyncOnlinePlayers(SyncOnlinePlayersPacket packet) {
        ChatClientCache.setOnlinePlayers(
                packet.players(), packet.totalOnline());
    }
}
