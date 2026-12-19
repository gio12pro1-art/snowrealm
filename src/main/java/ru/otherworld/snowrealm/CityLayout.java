package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Общие координаты города. Центр (ёлка) задаётся в конфиге, всё остальное считается от него. */
public final class CityLayout {
    private CityLayout() {}

    /** Верхний твёрдый блок плоской земли (см. dimension/snow_realm.json: 1+5+2+1 слоёв). */
    public static final int GROUND_Y = 8;
    public static final int STAND_Y = GROUND_Y + 1;

    public static final int TREE_HEIGHT = 52;
    public static final int HALL_Z = 68;          // ратуша южнее ёлки
    public static final int ARRIVAL_Z = -42;      // площадка прибытия севернее ёлки
    public static final int PORTAL_Z = -47;       // алтарь-портал возврата
    public static final int CLOCK_CENTER_Y = 38;  // высота центра циферблата над землёй
    public static final int CLOCK_RADIUS = 7;
    public static final int LIMIT_RADIUS = 118;   // дальше игроков не пускаем (круглая граница мира)

    public static int cx() { return SnowConfig.CITY_X.get(); }

    public static int cz() { return SnowConfig.CITY_Z.get(); }

    public static BlockPos center() { return new BlockPos(cx(), GROUND_Y, cz()); }

    public static BlockPos at(int dx, int dy, int dz) {
        return new BlockPos(cx() + dx, GROUND_Y + dy, cz() + dz);
    }

    public static Vec3 arrival(RandomSource r) {
        double x = cx() + 0.5 + (r.nextDouble() - 0.5) * 6.0;
        double z = cz() + ARRIVAL_Z + 0.5 + (r.nextDouble() - 0.5) * 3.0;
        return new Vec3(x, STAND_Y, z);
    }

    public static BlockPos portalAltarPos() { return at(0, 1, PORTAL_Z); }

    /** Где стоит надпись с обратным отсчётом: в центре циферблата, чуть перед стеной башни. */
    public static Vec3 clockTextPos() {
        return new Vec3(cx() + 0.5, GROUND_Y + CLOCK_CENTER_Y + 0.5, cz() + HALL_Z - 0.08);
    }

    public static Vec3 starPos() {
        return new Vec3(cx() + 0.5, GROUND_Y + TREE_HEIGHT + 4.0, cz() + 0.5);
    }

    public static Vec3 santaStandPos() {
        return new Vec3(cx() + 9.5, STAND_Y, cz() - 16.5);
    }
}
