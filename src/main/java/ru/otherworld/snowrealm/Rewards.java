package ru.otherworld.snowrealm;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/** Разбор таблиц наград из конфига и выдача предметов. */
public final class Rewards {
    private Rewards() {}

    public record Reward(Item item, int count, int weight, String name) {}

    public static List<Reward> parse(List<? extends String> lines) {
        List<Reward> out = new ArrayList<>();
        for (String line : lines) {
            try {
                String[] p = line.split(",", 4);
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(p[0].trim()));
                if (item == null || item == Items.AIR) {
                    SnowRealmMod.LOGGER.warn("[SnowRealm] Неизвестный предмет в награде: {}", line);
                    continue;
                }
                int count = p.length > 1 ? Integer.parseInt(p[1].trim()) : 1;
                int weight = p.length > 2 ? Integer.parseInt(p[2].trim()) : 1;
                String name = p.length > 3 ? p[3].trim() : "";
                out.add(new Reward(item, Math.max(1, count), Math.max(1, weight), name));
            } catch (Exception e) {
                SnowRealmMod.LOGGER.warn("[SnowRealm] Не удалось разобрать награду: {}", line);
            }
        }
        return out;
    }

    public static ItemStack stack(Reward r) {
        ItemStack s = new ItemStack(r.item(), r.count());
        if (!r.name().isEmpty()) s.setHoverName(Component.literal(r.name()));
        return s;
    }

    public static Reward pickWeighted(List<Reward> list, RandomSource rnd) {
        if (list.isEmpty()) return null;
        int total = 0;
        for (Reward r : list) total += r.weight();
        int roll = rnd.nextInt(total);
        for (Reward r : list) {
            roll -= r.weight();
            if (roll < 0) return r;
        }
        return list.get(list.size() - 1);
    }

    /** Кладёт предмет в инвентарь, а если места нет, выбрасывает под ноги игроку. */
    public static void give(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s) && !s.isEmpty()) {
            ItemEntity e = p.drop(s, false);
            if (e != null) {
                e.setNoPickUpDelay();
                e.setTarget(p.getUUID());
            }
        }
    }
}
