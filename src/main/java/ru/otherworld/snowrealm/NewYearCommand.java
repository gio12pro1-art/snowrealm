package ru.otherworld.snowrealm;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Команды /newyear ... Доступны только операторам (уровень 2). */
@Mod.EventBusSubscriber(modid = SnowRealmMod.MOD_ID)
public final class NewYearCommand {
    private NewYearCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        d.register(Commands.literal("newyear")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("start")
                        .executes(c -> start(c.getSource(), SnowConfig.MAIN_MINUTES.get() * 60))
                        .then(Commands.argument("seconds_to_midnight", IntegerArgumentType.integer(5, 86400))
                                .executes(c -> start(c.getSource(), IntegerArgumentType.getInteger(c, "seconds_to_midnight")))))
                .then(Commands.literal("stop").executes(c -> {
                    EventManager.forceStop(c.getSource().getServer());
                    return ok(c.getSource(), "Ивент остановлен, игроки возвращены, портал закрыт.");
                }))
                .then(Commands.literal("open").executes(c -> {
                    EventManager.setAccess(c.getSource().getServer(), true);
                    return ok(c.getSource(), "Доступ в «Снежный предел» открыт.");
                }))
                .then(Commands.literal("close").executes(c -> {
                    EventManager.setAccess(c.getSource().getServer(), false);
                    return ok(c.getSource(), "Доступ закрыт.");
                }))
                .then(Commands.literal("reload").executes(c -> {
                    EventManager.reload(c.getSource().getServer());
                    return ok(c.getSource(), "Настройки применены. " + EventManager.status(c.getSource().getServer()));
                }))
                .then(Commands.literal("settime")
                        .then(Commands.argument("datetime", StringArgumentType.greedyString())
                                .executes(c -> setTime(c.getSource(), StringArgumentType.getString(c, "datetime")))))
                .then(Commands.literal("status").executes(c -> ok(c.getSource(), EventManager.status(c.getSource().getServer()))))
                .then(Commands.literal("tp")
                        .executes(c -> tp(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> tp(c.getSource(), EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("leave")
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            if (!Teleporter.inRealm(p)) return fail(c.getSource(), "Вы не в «Снежном пределе».");
                            Teleporter.leave(p);
                            return 1;
                        }))
                .then(Commands.literal("rebuild").executes(c -> {
                    MinecraftServer s = c.getSource().getServer();
                    ServerLevel realm = s.getLevel(SnowRealmMod.REALM);
                    if (realm == null) return fail(c.getSource(), "Измерение не найдено.");
                    if (CityBuilder.building()) return fail(c.getSource(), "Город уже строится.");
                    CityBuilder.start(realm, EventData.get(s));
                    return ok(c.getSource(), "Постройка города запущена. Следите за логом сервера.");
                }))
                .then(Commands.literal("resetgifts").executes(c -> {
                    EventData data = EventData.get(c.getSource().getServer());
                    data.found.clear();
                    data.rewarded.clear();
                    data.setDirty();
                    return ok(c.getSource(), "Учёт найденных подарков и финальных наград сброшен.");
                })));
    }

    private static int ok(CommandSourceStack s, String msg) {
        s.sendSuccess(() -> Msg.line(msg), true);
        return 1;
    }

    private static int fail(CommandSourceStack s, String msg) {
        s.sendFailure(Component.literal(msg));
        return 0;
    }

    private static int start(CommandSourceStack s, int secondsToMidnight) {
        MinecraftServer server = s.getServer();
        EventData d = EventData.get(server);
        if (!d.cityBuilt) return fail(s, "Город ещё не построен (см. /newyear status).");
        EventManager.forceStart(server, secondsToMidnight);
        return ok(s, "Ивент запущен. До Нового года: " + secondsToMidnight + " сек.");
    }

    private static int tp(CommandSourceStack s, ServerPlayer p) {
        if (Teleporter.enter(p)) return ok(s, "Игрок " + p.getGameProfile().getName() + " перенесён в «Снежный предел».");
        return fail(s, "Не удалось перенести игрока (см. сообщение игроку).");
    }

    /** Сохраняет новое время старта в конфиг, чтобы оно пережило перезапуск сервера. */
    private static int setTime(CommandSourceStack s, String text) {
        try {
            LocalDateTime t = LocalDateTime.parse(text.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            ZoneId zone = ZoneId.of(SnowConfig.TIMEZONE.get().trim());
            long ms = t.atZone(zone).toInstant().toEpochMilli();
            if (ms + SnowConfig.MAIN_MINUTES.get() * 60_000L < System.currentTimeMillis())
                return fail(s, "Это время уже прошло.");
            SnowConfig.START_TIME.set(text.trim());
            SnowConfig.AUTO_SCHEDULE.set(true);
            SnowConfig.SPEC.save();
            EventData d = EventData.get(s.getServer());
            if (d.started && !d.done) return fail(s, "Ивент уже идёт: новое время сохранено в конфиг и применится после его завершения.");
            EventManager.reload(s.getServer());
            return ok(s, "Время начала: " + text.trim() + " (" + zone + "). " + EventManager.status(s.getServer()));
        } catch (Exception ex) {
            return fail(s, "Формат: /newyear settime 2026-12-31 20:00");
        }
    }
}
