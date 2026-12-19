package ru.otherworld.snowrealm;

import net.minecraftforge.common.ForgeConfigSpec;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Все настройки ивента. Файл: config/snowrealm-common.toml */
public final class SnowConfig {
    public static final ForgeConfigSpec SPEC;

    // --- расписание ---
    public static final ForgeConfigSpec.BooleanValue AUTO_SCHEDULE;
    public static final ForgeConfigSpec.ConfigValue<String> START_TIME;
    public static final ForgeConfigSpec.ConfigValue<String> TIMEZONE;
    public static final ForgeConfigSpec.IntValue MAIN_MINUTES;
    public static final ForgeConfigSpec.IntValue COUNTDOWN_SECONDS;
    public static final ForgeConfigSpec.IntValue AFTERGLOW_MINUTES;

    // --- салюты и Санта ---
    public static final ForgeConfigSpec.IntValue INTRO_SHOW_SECONDS;
    public static final ForgeConfigSpec.IntValue FINALE_SHOW_SECONDS;
    public static final ForgeConfigSpec.IntValue SANTA_FLIGHT_SECONDS;
    public static final ForgeConfigSpec.IntValue REWARD_DELAY_SECONDS;
    public static final ForgeConfigSpec.IntValue TREE_GIFTS_MINUTES_BEFORE;
    public static final ForgeConfigSpec.IntValue TREE_GIFTS_COUNT;
    public static final ForgeConfigSpec.IntValue HIDDEN_GIFTS;

    // --- переключатели механик ---
    public static final ForgeConfigSpec.BooleanValue ENABLE_INTRO_SHOW;
    public static final ForgeConfigSpec.BooleanValue ENABLE_FINALE_SHOW;
    public static final ForgeConfigSpec.BooleanValue ENABLE_SANTA;
    public static final ForgeConfigSpec.BooleanValue ENABLE_HIDDEN_GIFTS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_FINALE_REWARD;
    public static final ForgeConfigSpec.BooleanValue ENABLE_SNOW_PARTICLES;
    public static final ForgeConfigSpec.BooleanValue ENABLE_MUSIC;
    public static final ForgeConfigSpec.BooleanValue AUTO_BUILD_CITY;
    public static final ForgeConfigSpec.BooleanValue ADMIN_BYPASS;

    // --- тексты и звук ---
    public static final ForgeConfigSpec.ConfigValue<String> GREETING_TITLE;
    public static final ForgeConfigSpec.ConfigValue<String> GREETING_SUBTITLE;
    public static final ForgeConfigSpec.ConfigValue<String> MUSIC_SOUND;
    public static final ForgeConfigSpec.IntValue MUSIC_LOOP_SECONDS;

    // --- координаты ---
    public static final ForgeConfigSpec.IntValue CITY_X;
    public static final ForgeConfigSpec.IntValue CITY_Z;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> FALLBACK_RETURN;
    public static final ForgeConfigSpec.ConfigValue<String> FALLBACK_RETURN_DIM;

    // --- награды: "предмет,количество,вес,имя(необязательно)" ---
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> HIDDEN_GIFT_REWARDS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> FINALE_REWARDS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Расписание ивента").push("schedule");
        AUTO_SCHEDULE = b.comment("Запускать ивент автоматически по start_time")
                .define("auto_schedule", true);
        START_TIME = b.comment("Время начала ивента, формат: yyyy-MM-dd HH:mm (в часовом поясе timezone)")
                .define("start_time", "2026-12-31 20:00");
        TIMEZONE = b.comment("Часовой пояс, например Europe/Moscow")
                .define("timezone", "Europe/Moscow");
        MAIN_MINUTES = b.comment("Сколько минут от начала до наступления Нового года (до финала)")
                .defineInRange("main_minutes", 240, 1, 24 * 60);
        COUNTDOWN_SECONDS = b.comment("Длительность обратного отсчёта на часах ратуши, секунд")
                .defineInRange("countdown_seconds", 180, 15, 3600);
        AFTERGLOW_MINUTES = b.comment("Сколько минут измерение остаётся открытым после полуночи")
                .defineInRange("afterglow_minutes", 20, 1, 600);
        b.pop();

        b.comment("Салюты, Санта и подарки").push("show");
        INTRO_SHOW_SECONDS = b.comment("Длительность стартового салюта, секунд")
                .defineInRange("intro_show_seconds", 75, 5, 600);
        FINALE_SHOW_SECONDS = b.comment("Длительность финального салюта, секунд")
                .defineInRange("finale_show_seconds", 120, 10, 900);
        SANTA_FLIGHT_SECONDS = b.comment("Сколько секунд длится пролёт Санты на санях")
                .defineInRange("santa_flight_seconds", 30, 8, 300);
        REWARD_DELAY_SECONDS = b.comment("Через сколько секунд после полуночи выдаются финальные подарки")
                .defineInRange("reward_delay_seconds", 14, 0, 300);
        TREE_GIFTS_MINUTES_BEFORE = b.comment("За сколько минут до Нового года появляются подарки под ёлкой")
                .defineInRange("tree_gifts_minutes_before", 30, 1, 600);
        TREE_GIFTS_COUNT = b.comment("Сколько подарков появляется под ёлкой")
                .defineInRange("tree_gifts_count", 16, 0, 64);
        HIDDEN_GIFTS = b.comment("Сколько подарков спрятано по городу (максимум ограничен числом мест)")
                .defineInRange("hidden_gifts", 40, 0, 200);
        b.pop();

        b.comment("Включение и отключение механик").push("toggles");
        ENABLE_INTRO_SHOW = b.define("intro_show", true);
        ENABLE_FINALE_SHOW = b.define("finale_show", true);
        ENABLE_SANTA = b.define("santa", true);
        ENABLE_HIDDEN_GIFTS = b.define("hidden_gifts_enabled", true);
        ENABLE_FINALE_REWARD = b.define("finale_reward", true);
        ENABLE_SNOW_PARTICLES = b.comment("Частицы снегопада вокруг игроков (клиентская нагрузка минимальна)")
                .define("snow_particles", true);
        ENABLE_MUSIC = b.define("music", true);
        AUTO_BUILD_CITY = b.comment("Автоматически строить город при первом запуске сервера с модом")
                .define("auto_build_city", true);
        ADMIN_BYPASS = b.comment("Операторы в творческом режиме могут ломать и ставить блоки в измерении")
                .define("admin_bypass", true);
        b.pop();

        b.comment("Тексты и звук").push("text");
        GREETING_TITLE = b.define("greeting_title", "С НОВЫМ ГОДОМ!");
        GREETING_SUBTITLE = b.define("greeting_subtitle", "Сервер Otherworld поздравляет всех игроков!");
        MUSIC_SOUND = b.comment("ID звука для фоновой музыки в измерении (можно указать звук из своего ресурспака)")
                .define("music_sound", "minecraft:music_disc.cat");
        MUSIC_LOOP_SECONDS = b.comment("Через сколько секунд повторять музыку")
                .defineInRange("music_loop_seconds", 186, 10, 3600);
        b.pop();

        b.comment("Координаты").push("coordinates");
        CITY_X = b.comment("X центра города (ёлки) в измерении").defineInRange("city_x", 0, -100000, 100000);
        CITY_Z = b.comment("Z центра города (ёлки) в измерении").defineInRange("city_z", 0, -100000, 100000);
        FALLBACK_RETURN_DIM = b.comment("Измерение для запасной точки возврата")
                .define("fallback_return_dim", "minecraft:overworld");
        FALLBACK_RETURN = b.comment("Запасная точка возврата [x, y, z]. Пустой список = точка спавна мира.")
                .defineList("fallback_return", List.of(), o -> o instanceof Integer);
        b.pop();

        b.comment("Таблицы наград. Формат строки: предмет,количество,вес,имя (имя необязательно)").push("rewards");
        HIDDEN_GIFT_REWARDS = b.comment("Награда за найденный подарок: выбирается одна строка по весу")
                .defineList("hidden_gift_rewards", List.of(
                        "minecraft:cookie,8,30",
                        "minecraft:sweet_berries,16,20",
                        "minecraft:firework_rocket,6,25",
                        "minecraft:golden_apple,1,8",
                        "minecraft:emerald,3,10",
                        "minecraft:diamond,1,4",
                        "minecraft:cake,1,3"
                ), o -> o instanceof String);
        FINALE_REWARDS = b.comment("Финальный подарок: выдаются ВСЕ строки каждому участнику (вес не используется)")
                .defineList("finale_rewards", List.of(
                        "minecraft:firework_rocket,16,1,Новогодний салют",
                        "minecraft:diamond,3,1",
                        "minecraft:golden_apple,2,1",
                        "minecraft:cake,1,1,Новогодний торт",
                        "minecraft:experience_bottle,8,1"
                ), o -> o instanceof String);
        b.pop();

        SPEC = b.build();
    }

    private SnowConfig() {}

    /** Время начала из конфига в миллисекундах, либо 0 если формат неверен. */
    public static long configStartMs() {
        try {
            LocalDateTime t = LocalDateTime.parse(START_TIME.get().trim(),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            return t.atZone(ZoneId.of(TIMEZONE.get().trim())).toInstant().toEpochMilli();
        } catch (Exception e) {
            SnowRealmMod.LOGGER.error("[SnowRealm] Неверный start_time/timezone в конфиге", e);
            return 0L;
        }
    }
}
