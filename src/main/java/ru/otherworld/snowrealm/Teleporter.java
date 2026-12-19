package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Перенос игроков в «Снежный предел» и обратно. */
public final class Teleporter {
    private Teleporter() {}

    public static boolean inRealm(ServerPlayer p) {
        return p.level().dimension() == SnowRealmMod.REALM;
    }

    /** Вызывается порталом: туда или обратно в зависимости от того, где стоит игрок. */
    public static void use(ServerPlayer p) {
        if (inRealm(p)) leave(p);
        else enter(p);
    }

    public static boolean enter(ServerPlayer p) {
        MinecraftServer s = p.server;
        EventData d = EventData.get(s);
        ServerLevel realm = s.getLevel(SnowRealmMod.REALM);
        if (realm == null) {
            p.displayClientMessage(Msg.line("Измерение не найдено. Сообщите администратору."), false);
            return false;
        }
        if (!d.accessOpen && !p.hasPermissions(2)) {
            p.displayClientMessage(Msg.line("Доступ в «Снежный предел» сейчас закрыт."), true);
            return false;
        }
        if (!d.cityBuilt && !p.hasPermissions(2)) {
            p.displayClientMessage(Msg.line("Город ещё строится, подождите немного."), true);
            return false;
        }

        if (!inRealm(p)) {
            d.returns.put(p.getUUID(), new EventData.ReturnPoint(p.level().dimension().location(),
                    p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()));
            d.setDirty();
        }

        Vec3 a = CityLayout.arrival(p.getRandom());
        realm.getChunk((int) Math.floor(a.x) >> 4, (int) Math.floor(a.z) >> 4);
        p.teleportTo(realm, a.x, a.y, a.z, 0.0f, 0.0f);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0f;
        p.getPersistentData().putLong("snowrealm_cd", s.getTickCount() + 60L);
        EventManager.onArrive(p, d);
        return true;
    }

    /** Безопасно возвращает игрока в точку, откуда он пришёл, либо в запасную точку. */
    public static void leave(ServerPlayer p) {
        MinecraftServer s = p.server;
        EventData d = EventData.get(s);
        EventData.ReturnPoint rp = d.returns.remove(p.getUUID());
        d.setDirty();

        ServerLevel dest = null;
        double x = 0, y = 0, z = 0;
        float yaw = 0, pitch = 0;

        if (rp != null) {
            dest = s.getLevel(ResourceKey.create(Registries.DIMENSION, rp.dim()));
            if (dest != null && dest.dimension() != SnowRealmMod.REALM) {
                x = rp.x();
                y = rp.y();
                z = rp.z();
                yaw = rp.yaw();
                pitch = rp.pitch();
                Vec3 safe = findSafe(dest, x, y, z);
                if (safe == null) dest = null;
                else {
                    x = safe.x;
                    y = safe.y;
                    z = safe.z;
                }
            } else {
                dest = null;
            }
        }

        if (dest == null) {
            Vec3 f = fallback(s);
            dest = fallbackLevel(s);
            x = f.x;
            y = f.y;
            z = f.z;
        }

        dest.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
        p.teleportTo(dest, x, y, z, yaw, pitch);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0f;
        p.getPersistentData().putLong("snowrealm_cd", s.getTickCount() + 60L);
        EventManager.stopMusic(p);
    }

    public static void leaveAll(MinecraftServer s) {
        for (ServerPlayer p : List.copyOf(Msg.inRealm(s))) leave(p);
    }

    private static ServerLevel fallbackLevel(MinecraftServer s) {
        try {
            ServerLevel l = s.getLevel(ResourceKey.create(Registries.DIMENSION,
                    new ResourceLocation(SnowConfig.FALLBACK_RETURN_DIM.get())));
            if (l != null && l.dimension() != SnowRealmMod.REALM) return l;
        } catch (Exception ignored) {
        }
        return s.overworld();
    }

    private static Vec3 fallback(MinecraftServer s) {
        List<? extends Integer> c = SnowConfig.FALLBACK_RETURN.get();
        if (c.size() >= 3) return new Vec3(c.get(0) + 0.5, c.get(1), c.get(2) + 0.5);
        ServerLevel ow = s.overworld();
        BlockPos sp = ow.getSharedSpawnPos();
        ow.getChunk(sp.getX() >> 4, sp.getZ() >> 4);
        int y = ow.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                sp.getX(), sp.getZ());
        return new Vec3(sp.getX() + 0.5, y, sp.getZ() + 0.5);
    }

    /** Ищет рядом с точкой два свободных блока над твёрдой опорой. */
    private static Vec3 findSafe(ServerLevel l, double x, double y, double z) {
        l.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
        BlockPos base = BlockPos.containing(x, y, z);
        for (int dy = 0; dy <= 12; dy++) {
            BlockPos feet = base.above(dy);
            if (feet.getY() >= l.getMaxBuildHeight() - 2) break;
            if (l.getBlockState(feet).getCollisionShape(l, feet).isEmpty()
                    && l.getBlockState(feet.above()).getCollisionShape(l, feet.above()).isEmpty()
                    && !l.getBlockState(feet.below()).getCollisionShape(l, feet.below()).isEmpty()) {
                return new Vec3(x, feet.getY(), z);
            }
        }
        return null;
    }
}
