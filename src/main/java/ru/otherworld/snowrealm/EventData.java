package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** Всё состояние ивента. Хранится в мире и переживает перезапуск сервера. */
public class EventData extends SavedData {
    private static final String NAME = "snowrealm_event";

    public long startMs;
    public long midnightMs;
    public boolean started;
    public boolean done;
    public boolean accessOpen;
    public boolean introDone;
    public boolean treeGiftsDone;
    public boolean finaleStarted;
    public boolean rewardsGiven;
    public int brightStage;
    public boolean cityBuilt;
    public int cityVersion;
    public int giftTotal;

    public final List<GlobalPos> altars = new ArrayList<>();
    /** Заранее подготовленные места для спрятанных подарков (заполняется при постройке города). */
    public final List<Long> giftSpots = new ArrayList<>();
    public final Map<UUID, Set<Long>> found = new HashMap<>();
    public final Set<UUID> rewarded = new HashSet<>();
    public final Map<UUID, ReturnPoint> returns = new HashMap<>();

    public record ReturnPoint(ResourceLocation dim, double x, double y, double z, float yaw, float pitch) {}

    public static EventData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(EventData::load, EventData::new, NAME);
    }

    /** Сброс прогресса для нового запуска ивента (подарки, награды, стадии). */
    public void resetEventProgress() {
        started = false;
        done = false;
        introDone = false;
        treeGiftsDone = false;
        finaleStarted = false;
        rewardsGiven = false;
        brightStage = 0;
        found.clear();
        rewarded.clear();
        setDirty();
    }

    public static EventData load(CompoundTag t) {
        EventData d = new EventData();
        d.startMs = t.getLong("startMs");
        d.midnightMs = t.getLong("midnightMs");
        d.started = t.getBoolean("started");
        d.done = t.getBoolean("done");
        d.accessOpen = t.getBoolean("accessOpen");
        d.introDone = t.getBoolean("introDone");
        d.treeGiftsDone = t.getBoolean("treeGiftsDone");
        d.finaleStarted = t.getBoolean("finaleStarted");
        d.rewardsGiven = t.getBoolean("rewardsGiven");
        d.brightStage = t.getInt("brightStage");
        d.cityBuilt = t.getBoolean("cityBuilt");
        d.cityVersion = t.getInt("cityVersion");
        d.giftTotal = t.getInt("giftTotal");

        for (Tag e : t.getList("altars", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(c.getString("dim")));
            d.altars.add(GlobalPos.of(dim, BlockPos.of(c.getLong("pos"))));
        }
        for (long l : t.getLongArray("giftSpots")) d.giftSpots.add(l);
        for (Tag e : t.getList("found", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            Set<Long> s = new HashSet<>();
            for (long l : c.getLongArray("gifts")) s.add(l);
            d.found.put(c.getUUID("id"), s);
        }
        for (Tag e : t.getList("rewarded", Tag.TAG_COMPOUND)) {
            d.rewarded.add(((CompoundTag) e).getUUID("id"));
        }
        for (Tag e : t.getList("returns", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            d.returns.put(c.getUUID("id"), new ReturnPoint(new ResourceLocation(c.getString("dim")),
                    c.getDouble("x"), c.getDouble("y"), c.getDouble("z"), c.getFloat("yaw"), c.getFloat("pitch")));
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.putLong("startMs", startMs);
        t.putLong("midnightMs", midnightMs);
        t.putBoolean("started", started);
        t.putBoolean("done", done);
        t.putBoolean("accessOpen", accessOpen);
        t.putBoolean("introDone", introDone);
        t.putBoolean("treeGiftsDone", treeGiftsDone);
        t.putBoolean("finaleStarted", finaleStarted);
        t.putBoolean("rewardsGiven", rewardsGiven);
        t.putInt("brightStage", brightStage);
        t.putBoolean("cityBuilt", cityBuilt);
        t.putInt("cityVersion", cityVersion);
        t.putInt("giftTotal", giftTotal);

        ListTag al = new ListTag();
        for (GlobalPos g : altars) {
            CompoundTag c = new CompoundTag();
            c.putString("dim", g.dimension().location().toString());
            c.putLong("pos", g.pos().asLong());
            al.add(c);
        }
        t.put("altars", al);

        long[] spots = new long[giftSpots.size()];
        for (int i = 0; i < spots.length; i++) spots[i] = giftSpots.get(i);
        t.put("giftSpots", new LongArrayTag(spots));

        ListTag fl = new ListTag();
        for (Map.Entry<UUID, Set<Long>> e : found.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.getKey());
            long[] arr = new long[e.getValue().size()];
            int i = 0;
            for (long l : e.getValue()) arr[i++] = l;
            c.put("gifts", new LongArrayTag(arr));
            fl.add(c);
        }
        t.put("found", fl);

        ListTag rl = new ListTag();
        for (UUID u : rewarded) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", u);
            rl.add(c);
        }
        t.put("rewarded", rl);

        ListTag ret = new ListTag();
        for (Map.Entry<UUID, ReturnPoint> e : returns.entrySet()) {
            ReturnPoint p = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.getKey());
            c.putString("dim", p.dim().toString());
            c.putDouble("x", p.x());
            c.putDouble("y", p.y());
            c.putDouble("z", p.z());
            c.putFloat("yaw", p.yaw());
            c.putFloat("pitch", p.pitch());
            ret.add(c);
        }
        t.put("returns", ret);
        return t;
    }
}
