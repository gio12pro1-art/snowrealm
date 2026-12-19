package ru.otherworld.snowrealm;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Главный «дирижёр» ивента. Всё время считается по реальным часам сервера, поэтому
 * отсчёт одинаков для всех игроков, а после перезапуска сервера расписание не теряется.
 */
@Mod.EventBusSubscriber(modid = SnowRealmMod.MOD_ID)
public final class EventManager {
    private EventManager() {}

    private static long tick;
    private static boolean booted;
    private static int lastSec = -1;
    private static long finaleTick = -1;
    private static boolean countdownAnnounced;
    private static int errorCount;
    private static final Map<UUID, Long> MUSIC_UNTIL = new HashMap<>();
    private static final int[] FORCE_RANGE = {-6, 6};

    // ------------------------------------------------------------------ события Forge

    @SubscribeEvent
    public static void onStarting(ServerStartingEvent e) {
        booted = false;
        tick = 0;
        resetTransient();
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        FireworkShow.clear();
        SantaScene.finishFlight();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        try {
            tick(e.getServer());
        } catch (Exception ex) {
            // мод никогда не должен ронять сервер
            if (errorCount++ < 20) SnowRealmMod.LOGGER.error("[SnowRealm] Ошибка в тике ивента", ex);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        EventData d = EventData.get(p.server);
        if (Teleporter.inRealm(p)) {
            if (!d.accessOpen && !p.hasPermissions(2)) {
                Teleporter.leave(p);
                p.sendSystemMessage(Msg.line("Праздник закончился, вы возвращены в обычный мир."));
            } else {
                onArrive(p, d);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        MUSIC_UNTIL.remove(e.getEntity().getUUID());
    }

    // ------------------------------------------------------------------ главный тик

    private static void tick(MinecraftServer server) {
        ServerLevel realm = server.getLevel(SnowRealmMod.REALM);
        if (realm == null) return;
        EventData d = EventData.get(server);
        tick++;

        CityBuilder.pump(realm, d);
        FireworkShow.tickAll();
        SantaScene.tick();

        if (!booted) {
            booted = true;
            boot(server, d, realm);
        }

        long now = System.currentTimeMillis();
        if (d.startMs != 0 && !d.done && now >= d.startMs) {
            if (!d.started) startEvent(server, d, realm);
            runEvent(server, d, realm, now);
        }
        if (finaleTick >= 0) finaleTimeline(server, d, realm);

        if (tick % 20 == 0) secondly(server, d, realm, now);
        if (tick % 6 == 0 && SnowConfig.ENABLE_SNOW_PARTICLES.get()) snow(realm);
    }

    private static void boot(MinecraftServer server, EventData d, ServerLevel realm) {
        syncFromConfig(d);
        SantaScene.removeAll(realm);
        boolean running = d.started && !d.done;
        forceChunks(realm, running);
        if (running && SnowConfig.ENABLE_SANTA.get()) SantaScene.spawnStanding(realm);
        if (running && d.cityBuilt) CityBuilder.placeHiddenGifts(realm, d);
        if ((!d.cityBuilt || d.cityVersion != CityBuilder.VERSION) && SnowConfig.AUTO_BUILD_CITY.get()) {
            CityBuilder.start(realm, d);
        } else {
            CityBuilder.ensureClock(realm);
        }
        Portals.syncAll(server, d);
    }

    // ------------------------------------------------------------------ стадии

    private static void startEvent(MinecraftServer server, EventData d, ServerLevel realm) {
        d.started = true;
        d.done = false;
        d.accessOpen = true;
        d.setDirty();
        forceChunks(realm, true);
        Portals.syncAll(server, d);

        List<ServerPlayer> all = server.getPlayerList().getPlayers();
        Msg.titleAll(all,
                Component.literal("Снежный предел открыт!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                Component.literal("Праздник начался: ищите портал у алтаря").withStyle(ChatFormatting.WHITE),
                10, 80, 20);
        Msg.chatAll(server, Msg.line("Новогодний праздник начался! Портал в «Снежный предел» открыт для всех."));
        for (ServerPlayer p : all) {
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1.0f, 1.0f);
        }

        if (SnowConfig.ENABLE_SANTA.get()) SantaScene.spawnStanding(realm);
        CityBuilder.ensureClock(realm);
        if (d.cityBuilt) CityBuilder.placeHiddenGifts(realm, d);
        if (!d.introDone) {
            d.introDone = true;
            if (SnowConfig.ENABLE_INTRO_SHOW.get()) {
                FireworkShow.start(realm, center(), SnowConfig.INTRO_SHOW_SECONDS.get(), false);
            }
        }
        lastSec = -1;
    }

    private static void runEvent(MinecraftServer server, EventData d, ServerLevel realm, long now) {
        long toMid = d.midnightMs - now;

        if (!d.treeGiftsDone && toMid <= SnowConfig.TREE_GIFTS_MINUTES_BEFORE.get() * 60_000L) {
            d.treeGiftsDone = true;
            d.setDirty();
            int n = CityBuilder.placeTreeGifts(realm, d);
            if (n > 0) {
                Msg.chatAll(server, Msg.line("Под большой ёлкой появились новогодние подарки!"));
                Msg.titleAll(Msg.inRealm(server), Component.literal("Подарки под ёлкой!").withStyle(ChatFormatting.GOLD),
                        Component.literal("Загляните к центральной ёлке").withStyle(ChatFormatting.WHITE), 10, 60, 20);
            }
        }

        if (toMid > 0) {
            int sec = (int) Math.ceil(toMid / 1000.0);
            if (sec != lastSec) {
                lastSec = sec;
                onSecond(server, d, realm, sec);
            }
        } else if (!d.finaleStarted) {
            startFinale(server, d, realm, now);
        }

        if (now >= d.midnightMs + SnowConfig.AFTERGLOW_MINUTES.get() * 60_000L) {
            endEvent(server, d, realm);
        }
    }

    /** Вызывается ровно один раз в каждую секунду обратного отсчёта (для всех игроков одновременно). */
    private static void onSecond(MinecraftServer server, EventData d, ServerLevel realm, int sec) {
        int cd = SnowConfig.COUNTDOWN_SECONDS.get();
        boolean counting = sec <= cd;
        List<ServerPlayer> inRealm = realm.players();

        CityBuilder.setClock(realm, counting ? formatMs(sec * 1000L, false) : formatMs(sec * 1000L, true),
                counting ? "gold" : "white");

        if (!counting) return;

        if (!countdownAnnounced) {
            countdownAnnounced = true;
            Msg.chatAll(server, Msg.line("Через " + (cd / 60 > 0 ? cd / 60 + " мин." : cd + " сек.")
                    + " наступит Новый год! Собирайтесь у ёлки на главной площади."));
            Msg.titleAll(inRealm, Component.literal("Скоро Новый год!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.literal("Обратный отсчёт на часах ратуши").withStyle(ChatFormatting.WHITE), 10, 70, 20);
        }

        int stage = sec <= 10 ? 4 : stageFor(sec, cd);
        if (stage > d.brightStage) {
            d.brightStage = stage;
            d.setDirty();
            CityBuilder.brighten(realm, stage);
        }

        for (ServerPlayer p : inRealm) {
            Msg.actionbar(p, Component.literal("До Нового года: " + formatMs(sec * 1000L, false))
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        if (sec <= 10) {
            Component big = Component.literal(String.valueOf(sec)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            Msg.titleAll(inRealm, big, Component.literal("до Нового года").withStyle(ChatFormatting.WHITE), 0, 22, 0);
            float pitch = 0.8f + (10 - sec) * 0.06f;
            for (ServerPlayer p : inRealm) {
                p.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 1.2f, pitch);
            }
        }
    }

    private static int stageFor(int sec, int cd) {
        double frac = 1.0 - (double) sec / cd;
        return frac >= 0.75 ? 3 : frac >= 0.5 ? 2 : frac >= 0.25 ? 1 : 0;
    }

    private static void startFinale(MinecraftServer server, EventData d, ServerLevel realm, long now) {
        d.finaleStarted = true;
        d.brightStage = 5;
        d.setDirty();
        CityBuilder.lightTree(realm);
        CityBuilder.brighten(realm, 5);
        CityBuilder.setClock(realm, "С НОВЫМ ГОДОМ!", "gold");

        boolean late = now - d.midnightMs > 60_000L; // сервер был выключен в полночь: без шоу
        if (late) {
            d.rewardsGiven = true;
            return;
        }
        finaleTick = tick;

        for (ServerPlayer p : realm.players()) stopMusic(p);
        Msg.titleAll(realm.players(),
                Component.literal(SnowConfig.GREETING_TITLE.get()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.literal(SnowConfig.GREETING_SUBTITLE.get()).withStyle(ChatFormatting.WHITE), 5, 120, 30);
        Msg.chatAll(server, Msg.prefix().append(Component.literal(SnowConfig.GREETING_TITLE.get() + " "
                + SnowConfig.GREETING_SUBTITLE.get()).withStyle(ChatFormatting.GOLD)));

        if (SnowConfig.ENABLE_FINALE_SHOW.get()) {
            FireworkShow.start(realm, center(), SnowConfig.FINALE_SHOW_SECONDS.get(), true);
        }
        if (SnowConfig.ENABLE_SANTA.get()) {
            SantaScene.startFlight(realm, SnowConfig.SANTA_FLIGHT_SECONDS.get());
        }
    }

    /** Покадровая часть финала: колокола, свечение звезды и выдача подарков. */
    private static void finaleTimeline(MinecraftServer server, EventData d, ServerLevel realm) {
        long t = tick - finaleTick;
        Vec3 c = center();
        Vec3 star = CityLayout.starPos();

        if (t < 300 && t % 25 == 0) {
            realm.playSound(null, c.x, CityLayout.STAND_Y + 20, c.z, SoundEvents.BELL_BLOCK,
                    SoundSource.AMBIENT, 12.0f, 0.7f);
        }
        if (t < 240 && t % 7 == 0) {
            float[] scale = {1.0f, 1.12f, 1.26f, 1.5f, 1.68f};
            float pitch = scale[(int) (t / 7 % scale.length)];
            realm.playSound(null, c.x, CityLayout.STAND_Y + 20, c.z, SoundEvents.NOTE_BLOCK_BELL.value(),
                    SoundSource.AMBIENT, 10.0f, pitch);
        }
        if (t < 600 && t % 2 == 0) {
            realm.sendParticles(ParticleTypes.END_ROD, star.x, star.y, star.z, 6, 0.4, 5.0, 0.4, 0.03);
        }
        if (t < 400 && t % 10 == 0) {
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6.0 + t * 0.05;
                realm.sendParticles(ParticleTypes.FIREWORK, c.x + Math.cos(a) * 15.0, CityLayout.STAND_Y + 1.0,
                        c.z + Math.sin(a) * 15.0, 1, 0.1, 1.5, 0.1, 0.05);
            }
        }

        if (t == SnowConfig.REWARD_DELAY_SECONDS.get() * 20L) {
            d.rewardsGiven = true;
            d.setDirty();
            for (ServerPlayer p : List.copyOf(realm.players())) giveFinale(p, d);
        }

        long endTick = Math.max(Math.max(SnowConfig.FINALE_SHOW_SECONDS.get(), SnowConfig.SANTA_FLIGHT_SECONDS.get()) * 20L + 40L,
                SnowConfig.REWARD_DELAY_SECONDS.get() * 20L + 20L);
        if (t > endTick) finaleTick = -1;
    }

    private static void giveFinale(ServerPlayer p, EventData d) {
        if (!SnowConfig.ENABLE_FINALE_REWARD.get()) return;
        if (!d.rewarded.add(p.getUUID())) return; // уже получал: от дублей защищает и перезаход
        d.setDirty();
        for (Rewards.Reward r : Rewards.parse(SnowConfig.FINALE_REWARDS.get())) {
            Rewards.give(p, Rewards.stack(r));
        }
        p.sendSystemMessage(Msg.line("Санта оставил вам новогодние подарки. С Новым годом!"));
        p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    private static void endEvent(MinecraftServer server, EventData d, ServerLevel realm) {
        FireworkShow.clear();
        SantaScene.removeAll(realm);
        Teleporter.leaveAll(server);
        d.accessOpen = false;
        d.started = false;
        d.done = true;
        d.setDirty();
        Portals.syncAll(server, d);
        CityBuilder.removeHiddenGifts(realm, d);
        CityBuilder.brighten(realm, 0);
        forceChunks(realm, false);
        CityBuilder.setClock(realm, "Снежный предел", "white");
        resetTransient();
        Msg.chatAll(server, Msg.line("Праздник завершён, портал закрыт. До встречи в следующем году!"));
        syncFromConfig(d);
    }

    // ------------------------------------------------------------------ каждую секунду

    private static void secondly(MinecraftServer server, EventData d, ServerLevel realm, long now) {
        if (tick % 100 == 0) Portals.syncAll(server, d);

        boolean musicOk = d.started && !d.done && SnowConfig.ENABLE_MUSIC.get()
                && (d.midnightMs - now > 25_000L || now > d.midnightMs + 150_000L);

        for (ServerPlayer p : List.copyOf(realm.players())) {
            p.getFoodData().setFoodLevel(20);

            double lim = CityLayout.LIMIT_RADIUS;
            double dx = p.getX() - (CityLayout.cx() + 0.5), dz = p.getZ() - (CityLayout.cz() + 0.5);
            double dist = Math.hypot(dx, dz);
            if (p.getY() < 3.0) {
                Vec3 a = CityLayout.arrival(p.getRandom());
                p.teleportTo(realm, a.x, a.y, a.z, p.getYRot(), 0.0f);
                p.fallDistance = 0.0f;
            } else if (dist > lim) {
                double k = (lim - 6.0) / dist;
                double nx = CityLayout.cx() + 0.5 + dx * k, nz = CityLayout.cz() + 0.5 + dz * k;
                int ny = CityLayout.GROUND_Y + CityBuilder.hillHeightAt((int) Math.floor(nx), (int) Math.floor(nz)) + 1;
                p.teleportTo(realm, nx, ny, nz, p.getYRot(), 0.0f);
                p.displayClientMessage(Msg.line("Дальше только снежная даль: возвращайтесь к ёлке!"), true);
            }

            if (musicOk) {
                long until = MUSIC_UNTIL.getOrDefault(p.getUUID(), 0L);
                if (tick >= until) {
                    playMusic(p);
                    MUSIC_UNTIL.put(p.getUUID(), tick + SnowConfig.MUSIC_LOOP_SECONDS.get() * 20L);
                }
            }
        }
    }

    private static void snow(ServerLevel realm) {
        for (ServerPlayer p : realm.players()) {
            realm.sendParticles(p, ParticleTypes.SNOWFLAKE, false, p.getX(), p.getY() + 7.0, p.getZ(),
                    14, 9.0, 4.0, 9.0, 0.01);
        }
    }

    // ------------------------------------------------------------------ вспомогательное

    public static void onArrive(ServerPlayer p, EventData d) {
        lastSec = -1; // обновим часы сразу
        p.sendSystemMessage(Msg.line("Добро пожаловать в «Снежный предел»! Ищите подарки и ждите полуночи у ёлки."));
        if (d.started && !d.done && SnowConfig.ENABLE_SANTA.get()) SantaScene.greet(p);
        if (d.rewardsGiven) giveFinale(p, d);
        MUSIC_UNTIL.remove(p.getUUID());
    }

    private static void playMusic(ServerPlayer p) {
        SoundEvent se = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(SnowConfig.MUSIC_SOUND.get()));
        if (se != null) p.playNotifySound(se, SoundSource.RECORDS, 0.9f, 1.0f);
    }

    public static void stopMusic(ServerPlayer p) {
        p.connection.send(new ClientboundStopSoundPacket(null, SoundSource.RECORDS));
        MUSIC_UNTIL.remove(p.getUUID());
    }

    private static Vec3 center() {
        return new Vec3(CityLayout.cx() + 0.5, CityLayout.STAND_Y, CityLayout.cz() + 0.5);
    }

    private static void forceChunks(ServerLevel realm, boolean on) {
        int ccx = CityLayout.cx() >> 4, ccz = CityLayout.cz() >> 4;
        for (int x = FORCE_RANGE[0]; x <= FORCE_RANGE[1]; x++) {
            for (int z = FORCE_RANGE[0]; z <= FORCE_RANGE[1]; z++) {
                realm.setChunkForced(ccx + x, ccz + z, on);
            }
        }
    }

    private static void resetTransient() {
        lastSec = -1;
        finaleTick = -1;
        countdownAnnounced = false;
        MUSIC_UNTIL.clear();
        FireworkShow.clear();
    }

    private static String formatMs(long ms, boolean withHours) {
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return withHours ? String.format("%02d:%02d:%02d", h, m, sec) : String.format("%02d:%02d", s / 60, sec);
    }

    /** Подтягивает расписание из конфига, если сейчас ивент не идёт. */
    public static void syncFromConfig(EventData d) {
        if (!SnowConfig.AUTO_SCHEDULE.get()) return;
        if (d.started && !d.done) return;
        long cfg = SnowConfig.configStartMs();
        if (cfg == 0L) return;
        long mid = cfg + SnowConfig.MAIN_MINUTES.get() * 60_000L;
        long end = mid + SnowConfig.AFTERGLOW_MINUTES.get() * 60_000L;
        if (d.startMs == cfg) {
            if (d.midnightMs != mid) {
                d.midnightMs = mid;
                d.setDirty();
            }
            return;
        }
        if (end <= System.currentTimeMillis()) return; // это время уже прошло: заново не запускаем
        d.startMs = cfg;
        d.midnightMs = mid;
        d.resetEventProgress();
        resetTransient();
    }

    // ------------------------------------------------------------------ команды админа

    public static void forceStart(MinecraftServer server, long secondsToMidnight) {
        EventData d = EventData.get(server);
        ServerLevel realm = server.getLevel(SnowRealmMod.REALM);
        if (realm != null && d.started && !d.done) endEventQuiet(server, d, realm);
        long now = System.currentTimeMillis();
        d.startMs = now;
        d.midnightMs = now + secondsToMidnight * 1000L;
        d.resetEventProgress();
        resetTransient();
    }

    public static void forceStop(MinecraftServer server) {
        EventData d = EventData.get(server);
        ServerLevel realm = server.getLevel(SnowRealmMod.REALM);
        if (realm == null) return;
        endEvent(server, d, realm);
    }

    private static void endEventQuiet(MinecraftServer server, EventData d, ServerLevel realm) {
        FireworkShow.clear();
        SantaScene.removeAll(realm);
        Teleporter.leaveAll(server);
    }

    public static void setAccess(MinecraftServer server, boolean open) {
        EventData d = EventData.get(server);
        d.accessOpen = open;
        d.setDirty();
        Portals.syncAll(server, d);
    }

    public static void reload(MinecraftServer server) {
        EventData d = EventData.get(server);
        syncFromConfig(d);
        d.setDirty();
    }

    public static String status(MinecraftServer server) {
        EventData d = EventData.get(server);
        long now = System.currentTimeMillis();
        String phase;
        if (d.startMs == 0) phase = "нет расписания";
        else if (d.done) phase = "завершён";
        else if (now < d.startMs) phase = "ожидание старта (через " + formatMs(d.startMs - now, true) + ")";
        else if (now < d.midnightMs) phase = "идёт (до Нового года " + formatMs(d.midnightMs - now, true) + ")";
        else phase = "после полуночи";
        return "Ивент: " + phase + "; доступ: " + (d.accessOpen ? "открыт" : "закрыт")
                + "; город: " + (d.cityBuilt ? "готов" : (CityBuilder.building() ? "строится" : "не построен"))
                + "; игроков в измерении: " + Msg.inRealm(server).size();
    }
}
