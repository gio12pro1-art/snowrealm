package ru.otherworld.snowrealm;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Салют «по сценарию»: волны залпов с разными узорами, цветами и высотами.
 * Нагрузка ограничена: не более нескольких ракет за раз, всё считается по тикам.
 */
public final class FireworkShow {
    private static final List<FireworkShow> ACTIVE = new ArrayList<>();

    private static final int[][] PALETTES = {
            {0xFF2A2A, 0xFFD23F, 0xFFFFFF},
            {0x2AD1FF, 0x3F5BFF, 0xFFFFFF},
            {0x34E36A, 0xE8FF3F, 0xFFFFFF},
            {0xFF4FD8, 0xB04BFF, 0xFFE6FA},
            {0xFF8A1F, 0xFFD23F, 0xFF3B30},
            {0xFFFFFF, 0xC9E6FF, 0x7FD0FF},
    };

    private final ServerLevel level;
    private final Vec3 center;
    private final int totalTicks;
    private final boolean grand;
    private final RandomSource rnd;
    private int age;

    private FireworkShow(ServerLevel level, Vec3 center, int seconds, boolean grand) {
        this.level = level;
        this.center = center;
        this.totalTicks = seconds * 20;
        this.grand = grand;
        this.rnd = RandomSource.create(center.hashCode() * 31L + seconds);
    }

    public static void start(ServerLevel level, Vec3 center, int seconds, boolean grand) {
        ACTIVE.add(new FireworkShow(level, center, seconds, grand));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    public static boolean running() {
        return !ACTIVE.isEmpty();
    }

    public static void tickAll() {
        Iterator<FireworkShow> it = ACTIVE.iterator();
        while (it.hasNext()) {
            FireworkShow s = it.next();
            s.tick();
            if (s.age >= s.totalTicks) it.remove();
        }
    }

    private void tick() {
        age++;
        // темп нарастает к середине и стихает к концу, в большом шоу темп выше
        double progress = (double) age / totalTicks;
        int interval = grand ? (progress > 0.85 ? 12 : progress > 0.15 ? 7 : 10) : 12;
        if (age % interval != 0) return;

        int pattern = (age / interval) % 6;
        switch (pattern) {
            case 0 -> ring(10 + (grand ? 4 : 0), 44.0, pick(), 2);
            case 1 -> fan(7, 30.0);
            case 2 -> randomBurst(grand ? 8 : 5);
            case 3 -> ring(8, 26.0, pick(), 3);
            case 4 -> columns(grand ? 6 : 4);
            default -> randomBurst(grand ? 6 : 4);
        }
        if (grand && progress > 0.9 && age % (interval * 2) == 0) {
            ring(16, 36.0, PALETTES[rnd.nextInt(PALETTES.length)], 3); // заключительный залп
        }
    }

    private int[] pick() {
        return PALETTES[rnd.nextInt(PALETTES.length)];
    }

    private void ring(int count, double radius, int[] colors, int flight) {
        double off = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double a = off + i * (Math.PI * 2 / count);
            launch(center.x + Math.cos(a) * radius, center.z + Math.sin(a) * radius, colors, flight, i % 5);
        }
    }

    private void fan(int count, double dist) {
        int[] colors = pick();
        double base = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double a = base + (i - count / 2.0) * 0.28;
            launch(center.x + Math.cos(a) * dist, center.z + Math.sin(a) * dist, colors, 1 + i % 3, 2);
        }
    }

    private void columns(int count) {
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double d = 12 + rnd.nextDouble() * 50;
            launch(center.x + Math.cos(a) * d, center.z + Math.sin(a) * d, pick(), 3, 1);
        }
    }

    private void randomBurst(int count) {
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double d = 8 + rnd.nextDouble() * 60;
            launch(center.x + Math.cos(a) * d, center.z + Math.sin(a) * d, pick(), 1 + rnd.nextInt(3), rnd.nextInt(5));
        }
    }

    private void launch(double x, double z, int[] colors, int flight, int type) {
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        CompoundTag fw = new CompoundTag();
        fw.putByte("Flight", (byte) Math.max(1, Math.min(3, flight)));
        ListTag expl = new ListTag();
        CompoundTag e = new CompoundTag();
        e.putByte("Type", (byte) type);
        e.putIntArray("Colors", new int[]{colors[rnd.nextInt(colors.length)], colors[rnd.nextInt(colors.length)]});
        e.putIntArray("FadeColors", new int[]{colors[rnd.nextInt(colors.length)]});
        e.putByte("Trail", (byte) (rnd.nextInt(3) == 0 ? 1 : 0));
        e.putByte("Flicker", (byte) (rnd.nextInt(3) == 0 ? 1 : 0));
        expl.add(e);
        fw.put("Explosions", expl);
        stack.getOrCreateTag().put("Fireworks", fw);

        FireworkRocketEntity rocket = new FireworkRocketEntity(level, x, CityLayout.STAND_Y + 1.0, z, stack);
        level.addFreshEntity(rocket);
        if (rnd.nextInt(4) == 0) {
            level.playSound(null, x, CityLayout.STAND_Y, z, SoundEvents.FIREWORK_ROCKET_LAUNCH,
                    SoundSource.AMBIENT, 2.0f, 0.9f + rnd.nextFloat() * 0.3f);
        }
    }
}
