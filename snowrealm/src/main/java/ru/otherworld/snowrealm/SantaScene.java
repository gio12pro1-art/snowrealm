package ru.otherworld.snowrealm;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Санта: стоит у ёлки во время ивента, а в полночь пролетает над городом на санях
 * с оленями, сбрасывая красивые подарки. Сани собраны из display-сущностей, поэтому
 * это настоящая анимация, а не неподвижный NPC.
 */
public final class SantaScene {
    private SantaScene() {}

    public static final String TAG_SANTA = "snowrealm_santa";
    public static final String TAG_TEMP = "snowrealm_temp";

    private record Part(Entity entity, double dx, double dy, double dz) {}

    private static final List<Part> PARTS = new ArrayList<>();
    private static final List<Entity> DROPS = new ArrayList<>();
    private static final RandomSource RND = RandomSource.create();
    private static ServerLevel level;
    private static boolean flying;
    private static int age;
    private static int total;

    // ---------- Санта у ёлки ----------

    public static void spawnStanding(ServerLevel l) {
        removeAll(l);
        var p = CityLayout.santaStandPos();
        ArmorStand s = santaStand(l, p.x, p.y, p.z, TAG_SANTA);
        double dirX = CityLayout.cx() + 0.5 - p.x, dirZ = CityLayout.cz() + 0.5 - p.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dirX, dirZ));
        s.setYRot(yaw);
        s.yRotO = yaw;
        s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModBlocks.GIFT_ITEM.get()));
        l.addFreshEntity(s);
    }

    private static ArmorStand santaStand(ServerLevel l, double x, double y, double z, String tag) {
        ArmorStand s = new ArmorStand(l, x, y, z);
        s.setShowArms(true);
        s.setNoBasePlate(true);
        s.setNoGravity(true);
        s.setInvulnerable(true);
        s.setCustomName(Component.literal("Санта-Клаус").withStyle(net.minecraft.ChatFormatting.RED));
        s.setCustomNameVisible(true);
        s.addTag(tag);
        s.addTag(TAG_TEMP);
        s.setItemSlot(EquipmentSlot.HEAD, dyed(Items.LEATHER_HELMET, 0xC41212));
        s.setItemSlot(EquipmentSlot.CHEST, dyed(Items.LEATHER_CHESTPLATE, 0xC41212));
        s.setItemSlot(EquipmentSlot.LEGS, dyed(Items.LEATHER_LEGGINGS, 0xC41212));
        s.setItemSlot(EquipmentSlot.FEET, dyed(Items.LEATHER_BOOTS, 0x2B1B10));
        return s;
    }

    private static ItemStack dyed(net.minecraft.world.item.Item item, int color) {
        ItemStack st = new ItemStack(item);
        ((DyeableLeatherItem) item).setColor(st, color);
        return st;
    }

    public static void greet(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("Санта-Клаус: ")
                .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD)
                .append(Component.literal("Хо-хо-хо! Добро пожаловать в Снежный предел! Ищите подарки и ждите полуночи у ёлки!")
                        .withStyle(net.minecraft.ChatFormatting.WHITE)));
    }

    // ---------- Пролёт на санях ----------

    public static boolean isFlying() {
        return flying;
    }

    public static void startFlight(ServerLevel l, int seconds) {
        finishFlight();
        level = l;
        flying = true;
        age = 0;
        total = seconds * 20;

        // сани
        part("block_display", "red_concrete", -2.0, 0.0, -1.1, 4.0, 0.5, 2.2);
        part("block_display", "red_concrete", -2.0, 0.5, -1.1, 4.0, 1.0, 0.3);
        part("block_display", "red_concrete", -2.0, 0.5, 0.8, 4.0, 1.0, 0.3);
        part("block_display", "red_concrete", -2.0, 0.5, -1.1, 0.4, 1.8, 2.2);
        part("block_display", "red_concrete", 1.6, 0.5, -1.1, 0.4, 1.4, 2.2);
        part("block_display", "white_concrete", 1.2, 1.9, -1.1, 0.8, 0.2, 2.2);
        part("block_display", "gold_block", -2.6, -0.4, -0.95, 5.2, 0.25, 0.25);
        part("block_display", "gold_block", -2.6, -0.4, 0.7, 5.2, 0.25, 0.25);
        part("block_display", "gold_block", -1.5, -0.2, -0.95, 0.25, 0.5, 0.25);
        part("block_display", "gold_block", 1.2, -0.2, -0.95, 0.25, 0.5, 0.25);
        part("block_display", "gold_block", -1.5, -0.2, 0.7, 0.25, 0.5, 0.25);
        part("block_display", "gold_block", 1.2, -0.2, 0.7, 0.25, 0.5, 0.25);
        part("block_display", "white_concrete", -0.2, 0.5, -0.7, 1.3, 0.5, 1.4);
        part("block_display", "brown_wool", -1.7, 0.5, -0.7, 1.4, 1.5, 1.4);
        part("block_display", "sea_lantern", -2.2, 1.9, -1.1, 0.4, 0.4, 0.4);
        part("block_display", "sea_lantern", -2.2, 1.9, 0.7, 0.4, 0.4, 0.4);
        part("block_display", "glowstone", 1.8, 1.9, -1.1, 0.4, 0.4, 0.4);
        part("block_display", "glowstone", 1.8, 1.9, 0.7, 0.4, 0.4, 0.4);
        // упряжь
        part("block_display", "dark_oak_planks", 2.0, 0.6, -0.05, 9.0, 0.1, 0.1);
        part("block_display", "dark_oak_planks", 2.0, 0.6, -0.9, 9.0, 0.08, 0.08);
        part("block_display", "dark_oak_planks", 2.0, 0.6, 0.8, 9.0, 0.08, 0.08);

        // Санта в санях
        ArmorStand santa = santaStand(l, 0, 0, 0, TAG_SANTA);
        santa.setYRot(-90f);
        santa.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModBlocks.GIFT_ITEM.get()));
        l.addFreshEntity(santa);
        add(santa, 0.5, 1.0, 0.0);

        // олени (первый ряд и второй ряд)
        deer(l, 4.0, -0.9);
        deer(l, 4.0, 0.9);
        deer(l, 7.0, -0.9);
        deer(l, 7.0, 0.9);

        place(0.0);
    }

    private static void deer(ServerLevel l, double dx, double dz) {
        String snbt = "{id:\"minecraft:horse\",NoAI:1b,Silent:1b,Invulnerable:1b,NoGravity:1b,Tame:1b,"
                + "Variant:3,PersistenceRequired:1b,Tags:[\"" + TAG_TEMP + "\"],"
                + "CustomName:'{\"text\":\"Олень\",\"color\":\"gold\"}'}";
        Entity e = spawn(l, snbt);
        if (e != null) add(e, dx, 0.0, dz);
    }

    private static void part(String type, String block, double dx, double dy, double dz,
                             double sx, double sy, double sz) {
        String snbt = "{id:\"minecraft:" + type + "\",block_state:{Name:\"minecraft:" + block + "\"},"
                + "transformation:{left_translation:[0f,0f,0f],right_translation:[0f,0f,0f],"
                + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
                + "scale:[" + sx + "f," + sy + "f," + sz + "f]},"
                + "brightness:{sky:15,block:15},view_range:3.0f,Tags:[\"" + TAG_TEMP + "\"]}";
        Entity e = spawn(level, snbt);
        if (e != null) add(e, dx, dy, dz);
    }

    private static void add(Entity e, double dx, double dy, double dz) {
        e.setYRot(-90.0f);
        e.setYHeadRot(-90.0f);
        if (e instanceof LivingEntity le) {
            le.yBodyRot = -90.0f;
            le.yBodyRotO = -90.0f;
            le.yHeadRotO = -90.0f;
        }
        PARTS.add(new Part(e, dx, dy, dz));
    }

    private static Entity spawn(ServerLevel l, String snbt) {
        try {
            CompoundTag t = TagParser.parseTag(snbt);
            ListTag pos = new ListTag();
            pos.add(DoubleTag.valueOf(CityLayout.cx() - 130.0));
            pos.add(DoubleTag.valueOf(CityLayout.GROUND_Y + 60.0));
            pos.add(DoubleTag.valueOf(CityLayout.cz()));
            t.put("Pos", pos);
            Entity e = EntityType.loadEntityRecursive(t, l, en -> en);
            if (e != null) l.addFreshEntity(e);
            return e;
        } catch (Exception ex) {
            SnowRealmMod.LOGGER.error("[SnowRealm] Не удалось создать часть саней: {}", snbt, ex);
            return null;
        }
    }

    private static void place(double progress) {
        double x = CityLayout.cx() - 130.0 + 260.0 * progress;
        double y = CityLayout.GROUND_Y + 60.0 + Math.sin(progress * Math.PI * 6.0) * 1.8;
        double z = CityLayout.cz() + Math.sin(progress * Math.PI * 3.0) * 8.0;
        for (Part p : PARTS) {
            if (p.entity().isRemoved()) continue;
            p.entity().setPos(x + p.dx(), y + p.dy(), z + p.dz());
        }
    }

    public static void tick() {
        if (!flying || level == null) return;
        age++;
        double progress = Math.min(1.0, (double) age / total);
        place(progress);

        double x = CityLayout.cx() - 130.0 + 260.0 * progress;
        double y = CityLayout.GROUND_Y + 60.0;
        double z = CityLayout.cz();

        if (age % 2 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, x - 3.0, y + 0.5, z, 3, 0.4, 0.3, 0.4, 0.03);
            level.sendParticles(ParticleTypes.FIREWORK, x - 4.0, y + 0.3, z, 2, 0.5, 0.3, 0.5, 0.02);
        }
        if (age % 25 == 0) {
            level.playSound(null, x, y, z, SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 6.0f,
                    1.4f + RND.nextFloat() * 0.4f);
        }

        // сбрасываем подарки над площадью
        if (age % 4 == 0 && Math.abs(x - CityLayout.cx()) < 75.0 && DROPS.size() < 36) {
            dropGift(x, y - 2.0, CityLayout.cz() + (RND.nextDouble() - 0.5) * 50.0);
        }
        tickDrops();

        if (age >= total) finishFlight();
    }

    private static final net.minecraft.world.item.Item[] GIFT_HEADS = {
            Items.RED_SHULKER_BOX, Items.GREEN_SHULKER_BOX, Items.BLUE_SHULKER_BOX,
            Items.YELLOW_SHULKER_BOX, Items.PURPLE_SHULKER_BOX, Items.LIGHT_BLUE_SHULKER_BOX
    };

    private static void dropGift(double x, double y, double z) {
        ArmorStand st = new ArmorStand(level, x, y, z);
        st.setInvisible(true);
        st.setNoGravity(true);
        st.setInvulnerable(true);
        st.addTag(TAG_TEMP);
        st.setItemSlot(EquipmentSlot.HEAD, new ItemStack(GIFT_HEADS[RND.nextInt(GIFT_HEADS.length)]));
        level.addFreshEntity(st);
        DROPS.add(st);
    }

    private static void tickDrops() {
        Iterator<Entity> it = DROPS.iterator();
        while (it.hasNext()) {
            Entity e = it.next();
            if (e.isRemoved()) {
                it.remove();
                continue;
            }
            double ny = e.getY() - 0.55;
            if (ny <= CityLayout.STAND_Y + 0.2) {
                level.sendParticles(ParticleTypes.FIREWORK, e.getX(), CityLayout.STAND_Y + 0.5, e.getZ(),
                        10, 0.3, 0.3, 0.3, 0.08);
                level.playSound(null, e.getX(), CityLayout.STAND_Y, e.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.AMBIENT, 1.5f, 1.2f);
                e.discard();
                it.remove();
            } else {
                e.setPos(e.getX(), ny, e.getZ());
                if (age % 3 == 0) {
                    level.sendParticles(ParticleTypes.SNOWFLAKE, e.getX(), e.getY() + 1.0, e.getZ(), 1, 0.1, 0.1, 0.1, 0.0);
                }
            }
        }
    }

    public static void finishFlight() {
        for (Part p : PARTS) p.entity().discard();
        PARTS.clear();
        for (Entity e : DROPS) e.discard();
        DROPS.clear();
        flying = false;
    }

    /** Убирает всё, что создавал мод (в том числе оставшееся после аварийной остановки сервера). */
    public static void removeAll(ServerLevel l) {
        finishFlight();
        List<Entity> kill = new ArrayList<>();
        for (Entity e : l.getAllEntities()) {
            if (e.getTags().contains(TAG_TEMP)) kill.add(e);
        }
        for (Entity e : kill) e.discard();
    }
}
