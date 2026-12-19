package ru.otherworld.snowrealm;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** Мелкие помощники для сообщений игрокам. */
public final class Msg {
    private Msg() {}

    public static MutableComponent gold(String s) {
        return Component.literal(s).withStyle(ChatFormatting.GOLD);
    }

    public static MutableComponent prefix() {
        return Component.literal("[Снежный предел] ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
    }

    public static MutableComponent line(String s) {
        return prefix().append(Component.literal(s).withStyle(ChatFormatting.WHITE));
    }

    public static void title(ServerPlayer p, Component title, Component sub, int in, int stay, int out) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    public static void titleAll(List<ServerPlayer> players, Component title, Component sub, int in, int stay, int out) {
        for (ServerPlayer p : players) title(p, title, sub, in, stay, out);
    }

    public static void actionbar(ServerPlayer p, Component c) {
        p.sendSystemMessage(c, true);
    }

    public static void chatAll(MinecraftServer s, Component c) {
        s.getPlayerList().broadcastSystemMessage(c, false);
    }

    public static List<ServerPlayer> inRealm(MinecraftServer s) {
        ServerLevel l = s.getLevel(SnowRealmMod.REALM);
        return l == null ? List.of() : l.players();
    }
}
