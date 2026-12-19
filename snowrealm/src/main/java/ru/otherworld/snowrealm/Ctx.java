package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Локальная система координат постройки: u (вправо), y (вверх от земли), v (вглубь).
 * Постройку можно повернуть на 0..3 четверти оборота, все направления блоков поворачиваются вместе с ней.
 */
public final class Ctx {
    public static final int FLAGS = 18; // без обновления соседей, без выпадения предметов

    public final ServerLevel l;
    public final int ox, oz, rot;

    public Ctx(ServerLevel l, int ox, int oz, int rot) {
        this.l = l;
        this.ox = ox;
        this.oz = oz;
        this.rot = rot & 3;
    }

    public BlockPos p(int u, int y, int v) {
        int x, z;
        switch (rot) {
            case 0 -> { x = u; z = v; }
            case 1 -> { x = -v; z = u; }
            case 2 -> { x = -u; z = -v; }
            default -> { x = v; z = -u; }
        }
        return new BlockPos(ox + x, CityLayout.GROUND_Y + y, oz + z);
    }

    public Direction d(Direction local) {
        Direction r = local;
        for (int i = 0; i < rot; i++) r = r.getClockWise();
        return r;
    }

    public void set(int u, int y, int v, BlockState s) {
        l.setBlock(p(u, y, v), s, FLAGS);
    }

    public void set(int u, int y, int v, Block b) {
        set(u, y, v, b.defaultBlockState());
    }

    public void fill(int u1, int y1, int v1, int u2, int y2, int v2, Block b) {
        BlockState s = b.defaultBlockState();
        for (int u = Math.min(u1, u2); u <= Math.max(u1, u2); u++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int v = Math.min(v1, v2); v <= Math.max(v1, v2); v++)
                    set(u, y, v, s);
    }

    public BlockState get(int u, int y, int v) {
        return l.getBlockState(p(u, y, v));
    }

    // ---------- блоки с направлением ----------

    public BlockState hf(Block b, Direction local) {
        return b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d(local));
    }

    public BlockState stair(Block b, Direction local, boolean top) {
        return hf(b, local).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    public void stair(int u, int y, int v, Block b, Direction local, boolean top) {
        set(u, y, v, stair(b, local, top));
    }

    public void slab(int u, int y, int v, Block b, boolean top) {
        set(u, y, v, b.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM));
    }

    public void log(int u, int y, int v, Block b, Direction.Axis localAxis) {
        Direction.Axis a = localAxis;
        if (a != Direction.Axis.Y && (rot & 1) == 1) a = a == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        set(u, y, v, b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a));
    }

    public void door(int u, int y, int v, Block b, Direction localFacing) {
        BlockState low = hf(b, localFacing).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        set(u, y, v, low);
        set(u, y + 1, v, low.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** Кровать: изголовье в (u,v), ножная часть смещена по local-направлению. */
    public void bed(int u, int y, int v, Block b, Direction localHeadDir) {
        BlockState foot = hf(b, localHeadDir).setValue(BedBlock.PART, BedPart.FOOT);
        BlockState head = foot.setValue(BedBlock.PART, BedPart.HEAD);
        set(u, y, v, foot);
        set(u + localHeadDir.getStepX(), y, v + localHeadDir.getStepZ(), head);
    }

    public void candle(int u, int y, int v, Block b, int count) {
        set(u, y, v, b.defaultBlockState().setValue(CandleBlock.CANDLES, Math.max(1, Math.min(4, count)))
                .setValue(CandleBlock.LIT, true));
    }

    public void lantern(int u, int y, int v, boolean hanging) {
        set(u, y, v, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging));
    }

    public void leaves(int u, int y, int v, Block b) {
        set(u, y, v, b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
    }

    public void campfire(int u, int y, int v, Direction local) {
        set(u, y, v, hf(Blocks.CAMPFIRE, local).setValue(CampfireBlock.LIT, true));
    }

    public void pane(int u, int y, int v, Block b) {
        set(u, y, v, b);
    }
}
