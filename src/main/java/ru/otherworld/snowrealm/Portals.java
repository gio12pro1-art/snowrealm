package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Открытие и закрытие столбов портала над алтарями. */
public final class Portals {
    private Portals() {}

    public static void setOpen(Level level, BlockPos altar, boolean open) {
        BlockState portal = ModBlocks.PORTAL.get().defaultBlockState();
        for (int i = 1; i <= 2; i++) {
            BlockPos p = altar.above(i);
            BlockState cur = level.getBlockState(p);
            if (open) {
                if (cur.isAir()) level.setBlock(p, portal, 3);
            } else if (cur.is(ModBlocks.PORTAL.get())) {
                level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /** Приводит все загруженные алтари в соответствие с состоянием доступа. */
    public static void syncAll(MinecraftServer server, EventData d) {
        List<GlobalPos> copy = List.copyOf(d.altars);
        for (GlobalPos gp : copy) {
            ServerLevel lvl = server.getLevel(gp.dimension());
            if (lvl == null || !lvl.isLoaded(gp.pos())) continue;
            if (!lvl.getBlockState(gp.pos()).is(ModBlocks.ALTAR.get())) {
                d.altars.remove(gp);
                d.setDirty();
                continue;
            }
            setOpen(lvl, gp.pos(), d.accessOpen);
        }
    }
}
