package ru.otherworld.snowrealm;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Процедурная генерация «Снежного предела». Город строится по фиксированному плану,
 * маленькими порциями за тик (не вешает сервер) и только один раз.
 */
public final class CityBuilder {
    private CityBuilder() {}

    /** Увеличьте номер, чтобы город перестроился при следующем запуске сервера. */
    public static final int VERSION = 1;
    public static final String TAG_CLOCK = "snowrealm_clock";

    private static final ArrayDeque<Runnable> STEPS = new ArrayDeque<>();
    private static boolean building;
    private static int totalSteps;
    private static ServerLevel lvl;
    private static EventData data;

    private static UUID clockId;
    private static String lastClockText = "";

    private static final int GY = CityLayout.GROUND_Y;
    private static final Block[] DULL = {Blocks.RED_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.LIME_CONCRETE,
            Blocks.MAGENTA_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.ORANGE_CONCRETE};
    private static final Block[] LIT = {Blocks.SHROOMLIGHT, Blocks.OCHRE_FROGLIGHT, Blocks.VERDANT_FROGLIGHT,
            Blocks.PEARLESCENT_FROGLIGHT, Blocks.SEA_LANTERN, Blocks.GLOWSTONE};

    public static boolean building() { return building; }

    // =====================================================================  очередь

    public static void start(ServerLevel realm, EventData d) {
        if (building) return;
        lvl = realm;
        data = d;
        building = true;
        d.cityBuilt = false;
        d.giftSpots.clear();
        STEPS.clear();
        plan();
        totalSteps = STEPS.size();
        SnowRealmMod.LOGGER.info("[SnowRealm] Начинаю постройку города: {} шагов", totalSteps);
    }

    public static void pump(ServerLevel realm, EventData d) {
        if (!building) return;
        long deadline = System.nanoTime() + 9_000_000L;
        try {
            while (!STEPS.isEmpty() && System.nanoTime() < deadline) STEPS.poll().run();
        } catch (Exception e) {
            SnowRealmMod.LOGGER.error("[SnowRealm] Ошибка при постройке города", e);
        }
        if (STEPS.isEmpty()) {
            building = false;
            Collections.shuffle(d.giftSpots, new Random(20261231L));
            d.cityBuilt = true;
            d.cityVersion = VERSION;
            d.setDirty();
            SnowRealmMod.LOGGER.info("[SnowRealm] Город построен. Мест для подарков: {}", d.giftSpots.size());
            if (d.started && !d.done) placeHiddenGifts(realm, d);
        } else if (STEPS.size() % 40 == 0) {
            SnowRealmMod.LOGGER.info("[SnowRealm] Постройка города: {}%", 100 - STEPS.size() * 100 / Math.max(1, totalSteps));
        }
    }

    private static void step(Runnable r) { STEPS.add(r); }

    // =====================================================================  план

    private static void plan() {
        final int cx = CityLayout.cx(), cz = CityLayout.cz();
        step(() -> plaza(cx, cz));
        step(() -> roads(cx, cz));
        step(() -> arrival(cx, cz));
        step(() -> tree(cx, cz));
        step(() -> treeDecor(cx, cz));
        step(() -> hall(cx, cz));
        step(() -> rink(cx, cz));

        // дома: {угол, радиус, стиль}
        int[][] ring = {
                {0, 62, 4}, {24, 62, 5}, {48, 62, 0}, {132, 62, 1}, {156, 62, 2}, {180, 62, 3}, {204, 62, 0}, {228, 62, 6},
                {312, 62, 1}, {15, 87, 1}, {45, 87, 0}, {135, 87, 2}, {165, 87, 0}, {195, 87, 1}, {225, 87, 2},
                {315, 87, 0}, {345, 87, 1}
        };
        for (int[] h : ring) step(() -> house(cx, cz, h[0], h[1], h[2]));

        step(() -> stallsAndProps(cx, cz));
        step(() -> lampsAndRing(cx, cz));
        for (int z0 = -140; z0 < 140; z0 += 12) {
            final int zz = z0;
            step(() -> hills(cx, cz, zz, zz + 12));
        }
        for (int i = 0; i < 12; i++) {
            final int seed = i;
            step(() -> forest(cx, cz, seed));
        }
        step(() -> outskirtsDetails(cx, cz));
    }

    // =====================================================================  примитивы

    private static void set(int x, int y, int z, Block b) { lvl.setBlock(new BlockPos(x, y, z), b.defaultBlockState(), Ctx.FLAGS); }

    private static void set(int x, int y, int z, BlockState s) { lvl.setBlock(new BlockPos(x, y, z), s, Ctx.FLAGS); }

    private static void spot(int x, int y, int z) { data.giftSpots.add(new BlockPos(x, y, z).asLong()); }

    private static void lampPost(int x, int z, int h) {
        for (int y = 1; y <= h; y++) set(x, GY + y, z, Blocks.SPRUCE_FENCE);
        set(x, GY + h + 1, z, Blocks.LANTERN);
        set(x, GY + h + 2, z, Blocks.SNOW);
        set(x + 1, GY + h, z, Blocks.SPRUCE_TRAPDOOR.defaultBlockState());
    }

    private static int surface(int x, int z) { return GY + hillHeight(x, z); }

    // =====================================================================  площадь

    private static void plaza(int cx, int cz) {
        for (int dx = -41; dx <= 41; dx++)
            for (int dz = -41; dz <= 41; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 40.5) continue;
                Block b;
                double ang = Math.atan2(dz, dx);
                double spoke = Math.abs(Math.sin(ang * 4.0)) * d; // 8 лучей
                if (d < 18) b = Blocks.SNOW_BLOCK;
                else if (d < 20) b = ((dx + dz) & 1) == 0 ? Blocks.RED_NETHER_BRICKS : Blocks.NETHER_BRICKS;
                else if (d < 33) {
                    if (spoke < 1.2) b = Blocks.STONE_BRICKS;
                    else b = ((dx >> 1) + (dz >> 1) & 1) == 0 ? Blocks.POLISHED_DIORITE : Blocks.SMOOTH_STONE;
                } else if (d < 35) b = Blocks.SPRUCE_PLANKS;
                else if (d < 39) b = ((dx + dz) & 3) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK;
                else b = Blocks.STONE_BRICKS;
                set(cx + dx, GY, cz + dz, b);
            }
    }

    // =====================================================================  дороги

    private static void roads(int cx, int cz) {
        int[] angles = {0, 24, 48, 132, 156, 180, 204, 228, 312, 15, 45, 135, 165, 195, 225, 315, 345, 270};
        for (int a : angles) {
            double rad = Math.toRadians(a);
            int maxR = (a == 270) ? 45 : (a == 15 || a == 45 || a == 135 || a == 165 || a == 195 || a == 225 || a == 315 || a == 345) ? 80 : 56;
            for (int r = 40; r <= maxR; r++) road(cx + (int) Math.round(Math.cos(rad) * r), cz + (int) Math.round(Math.sin(rad) * r), r);
        }
        // кольцевая дорога
        for (int deg = 0; deg < 720; deg++) {
            double rad = Math.toRadians(deg * 0.5);
            road(cx + (int) Math.round(Math.cos(rad) * 75), cz + (int) Math.round(Math.sin(rad) * 75), deg);
        }
        // дорога к ратуше
        for (int z = 40; z <= 66; z++)
            for (int x = -3; x <= 3; x++) set(cx + x, GY, cz + z, Math.abs(x) == 3 ? Blocks.ANDESITE : Blocks.STONE_BRICKS);
    }

    private static void road(int x, int z, int k) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                set(x + dx, GY, z + dz, ((x + z + k) % 5 == 0) ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS);
        for (int dx = -2; dx <= 2; dx += 4) set(x + dx, GY, z, Blocks.ANDESITE);
    }

    // =====================================================================  арка прибытия и возвратный алтарь

    private static void arrival(int cx, int cz) {
        int z0 = cz + CityLayout.ARRIVAL_Z;
        for (int dx = -8; dx <= 8; dx++)
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 7.5) continue;
                set(cx + dx, GY, z0 + dz, d > 6.0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : (((dx + dz) & 1) == 0 ? Blocks.QUARTZ_BLOCK : Blocks.SMOOTH_QUARTZ));
            }
        int az = cz + CityLayout.PORTAL_Z;
        Ctx c = new Ctx(lvl, cx, az, 0);
        for (int dx = -3; dx <= 3; dx++) c.set(dx, 0, 0, Blocks.POLISHED_BLACKSTONE_BRICKS);
        for (int y = 1; y <= 6; y++) {
            c.log(-3, y, 0, Blocks.STRIPPED_DARK_OAK_LOG, net.minecraft.core.Direction.Axis.Y);
            c.log(3, y, 0, Blocks.STRIPPED_DARK_OAK_LOG, net.minecraft.core.Direction.Axis.Y);
        }
        for (int dx = -4; dx <= 4; dx++) {
            c.set(dx, 7, 0, Blocks.RED_NETHER_BRICKS);
            c.set(dx, 8, 0, Blocks.SNOW);
            if (dx % 2 == 0) c.lantern(dx, 6, 0, true);
        }
        for (int dx = -2; dx <= 2; dx++) c.leaves(dx, 7 + 0, 1, Blocks.SPRUCE_LEAVES); // гирлянда из хвои
        c.set(0, 1, 0, ModBlocks.ALTAR.get().defaultBlockState());
        c.set(0, 2, 0, ModBlocks.PORTAL.get().defaultBlockState());
        c.set(0, 3, 0, ModBlocks.PORTAL.get().defaultBlockState());
        for (int dx = -2; dx <= 2; dx++) for (int y = 1; y <= 3; y++) if (dx != 0) c.set(dx, y, 0, y == 1 ? Blocks.SEA_LANTERN : Blocks.AIR);
        lampPost(cx - 5, z0 + 5, 4);
        lampPost(cx + 5, z0 + 5, 4);
        lampPost(cx - 5, z0 - 5, 4);
        lampPost(cx + 5, z0 - 5, 4);
        // указатель-подсказка из блоков: лента из красной шерсти ведёт к ёлке
        for (int z = z0 + 8; z < cz - 40; z++) {
            set(cx, GY, z, z % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL);
        }
    }

    // =====================================================================  ёлка

    private static double treeRadius(int h) {
        if (h < 3 || h > 49) return 0;
        int tier = (h - 3) / 9, local = (h - 3) % 9;
        double maxR = 17.0 - tier * 3.2;
        double r = maxR - local * (maxR * 0.78 / 9.0);
        return Math.max(1.6, r);
    }

    private static List<int[]> garland() {
        List<int[]> out = new ArrayList<>();
        for (int s = 0; s < 3; s++) {
            double ang = s * Math.PI * 2.0 / 3.0;
            for (int h = 4; h <= 48; h++) {
                for (int k = 0; k < 3; k++) {
                    double t = h + k / 3.0;
                    double r = treeRadius(h) - 0.4;
                    double a = ang + t * 0.55;
                    out.add(new int[]{(int) Math.round(Math.cos(a) * r), h, (int) Math.round(Math.sin(a) * r), (int) (t * 2 + s * 2) % 6});
                }
            }
        }
        return out;
    }

    private static void tree(int cx, int cz) {
        // ствол и крона
        for (int h = 1; h <= CityLayout.TREE_HEIGHT; h++) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(cx + dx, GY + h, cz + dz, Blocks.SPRUCE_LOG);
        }
        BlockState leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        RandomSource rnd = RandomSource.create(77);
        for (int h = 3; h <= 49; h++) {
            double r = treeRadius(h);
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++)
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d > r || (Math.abs(dx) <= 1 && Math.abs(dz) <= 1)) continue;
                    boolean shell = d > r - 1.3;
                    if (shell && rnd.nextInt(9) == 0) set(cx + dx, GY + h, cz + dz, Blocks.SNOW_BLOCK);
                    else set(cx + dx, GY + h, cz + dz, leaves);
                }
            // снег на кончиках ветвей яруса
            if ((h - 3) % 9 == 0 || (h - 3) % 9 == 1) {
                int rr = (int) Math.round(r);
                for (int a = 0; a < 90; a++) {
                    double ang = a * Math.PI * 2 / 90.0;
                    set(cx + (int) Math.round(Math.cos(ang) * rr), GY + h + 1, cz + (int) Math.round(Math.sin(ang) * rr), Blocks.SNOW);
                }
            }
        }
        for (int h = 50; h <= 52; h++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (Math.abs(dx) + Math.abs(dz) <= (h == 52 ? 0 : 1)) set(cx + dx, GY + h, cz + dz, leaves);

        // шары: золотые, красные, синие, фиолетовые на внешней оболочке (не светятся)
        Block[] balls = {Blocks.GOLD_BLOCK, Blocks.RED_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.PURPLE_CONCRETE, Blocks.WHITE_CONCRETE};
        for (int i = 0; i < 520; i++) {
            int h = 5 + rnd.nextInt(43);
            double r = treeRadius(h) - 0.2;
            double a = rnd.nextDouble() * Math.PI * 2;
            set(cx + (int) Math.round(Math.cos(a) * r), GY + h, cz + (int) Math.round(Math.sin(a) * r), balls[rnd.nextInt(balls.length)]);
        }
        // ёлочные гирлянды: до полуночи тусклые, в полночь вспыхивают
        for (int[] g : garland()) set(cx + g[0], GY + g[1], cz + g[2], DULL[g[3]]);
        // постоянные тёплые огни на ветвях (фонари), чтобы ёлка была видна ночью
        for (int h = 6; h <= 46; h += 5) {
            double r = treeRadius(h) + 1.0;
            for (int a = 0; a < 8; a++) {
                double ang = a * Math.PI / 4 + h * 0.4;
                int x = cx + (int) Math.round(Math.cos(ang) * (r - 1)), z = cz + (int) Math.round(Math.sin(ang) * (r - 1));
                set(x, GY + h, z, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, false));
            }
        }
        star(cx, cz);
    }

    private static void star(int cx, int cz) {
        int y0 = GY + CityLayout.TREE_HEIGHT + 4;
        set(cx, y0, cz, Blocks.SEA_LANTERN);
        for (int i = 1; i <= 3; i++) {
            Block b = i == 3 ? Blocks.GOLD_BLOCK : Blocks.GLOWSTONE;
            set(cx, y0 + i, cz, b);
            set(cx, y0 - i, cz, i == 3 ? Blocks.GOLD_BLOCK : Blocks.GLOWSTONE);
            set(cx + i, y0, cz, b);
            set(cx - i, y0, cz, b);
            set(cx, y0, cz + i, b);
            set(cx, y0, cz - i, b);
        }
        for (int[] dd : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
            set(cx + dd[0], y0 + dd[1], cz, Blocks.GOLD_BLOCK);
            set(cx, y0 + dd[1], cz + dd[0], Blocks.GOLD_BLOCK);
            set(cx + dd[0] * 2, y0 + dd[1] * 2, cz, Blocks.YELLOW_CONCRETE);
            set(cx, y0 + dd[1] * 2, cz + dd[0] * 2, Blocks.YELLOW_CONCRETE);
        }
        set(cx, y0 - 4, cz, Blocks.SPRUCE_LOG);
    }

    public static void lightTree(ServerLevel realm) {
        lvl = realm;
        int cx = CityLayout.cx(), cz = CityLayout.cz();
        for (int[] g : garland()) set(cx + g[0], GY + g[1], cz + g[2], LIT[g[3]]);
        // мощное свечение на верхушке
        int top = GY + CityLayout.TREE_HEIGHT + 4;
        for (int dy = -2; dy <= 8; dy += 2) {
            for (int[] o : new int[][]{{0, 0}, {5, 0}, {-5, 0}, {0, 5}, {0, -5}}) {
                BlockPos p = new BlockPos(cx + o[0], top + dy + 4, cz + o[1]);
                if (realm.getBlockState(p).isAir()) set(p.getX(), p.getY(), p.getZ(), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
            }
        }
    }

    private static void treeDecor(int cx, int cz) {
        // ограда с фонарями вокруг основания
        for (int a = 0; a < 40; a++) {
            double ang = a * Math.PI * 2 / 40.0;
            int x = cx + (int) Math.round(Math.cos(ang) * 22), z = cz + (int) Math.round(Math.sin(ang) * 22);
            if (a % 4 == 0) lampPost(x, z, 3);
            else {
                set(x, GY + 1, z, Blocks.SPRUCE_FENCE);
                set(x, GY + 2, z, a % 2 == 0 ? Blocks.LANTERN : Blocks.AIR);
            }
        }
        // подарки под ёлкой: коробки разных размеров с лентами
        RandomSource r = RandomSource.create(555);
        Block[] boxes = {Blocks.RED_CONCRETE, Blocks.GREEN_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.PURPLE_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.WHITE_CONCRETE};
        Block[] ribbons = {Blocks.GOLD_BLOCK, Blocks.WHITE_WOOL, Blocks.RED_WOOL, Blocks.YELLOW_WOOL};
        for (int i = 0; i < 46; i++) {
            double ang = r.nextDouble() * Math.PI * 2, rad = 14 + r.nextDouble() * 6.5;
            int x = cx + (int) Math.round(Math.cos(ang) * rad), z = cz + (int) Math.round(Math.sin(ang) * rad);
            int sx = 1 + r.nextInt(3), sy = 1 + r.nextInt(2), sz = 1 + r.nextInt(3);
            Block box = boxes[r.nextInt(boxes.length)], rib = ribbons[r.nextInt(ribbons.length)];
            for (int dx = 0; dx < sx; dx++) for (int dz = 0; dz < sz; dz++) for (int dy = 0; dy < sy; dy++) {
                boolean mid = dx == sx / 2 || dz == sz / 2;
                set(x + dx, GY + 1 + dy, z + dz, mid && sx + sz > 2 ? rib : box);
            }
            set(x + sx / 2, GY + 1 + sy, z + sz / 2, Blocks.RED_CARPET);
        }
        // кольцо из сладких «трости» и свечей у ствола
        for (int a = 0; a < 24; a++) {
            double ang = a * Math.PI * 2 / 24.0;
            int x = cx + (int) Math.round(Math.cos(ang) * 3), z = cz + (int) Math.round(Math.sin(ang) * 3);
            set(x, GY + 1, z, a % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL);
            set(x, GY + 2, z, Blocks.RED_CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true).setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3));
        }
    }

    // ---- подарки под ёлкой и спрятанные

    private static BlockPos treeGiftPos(int i, int n) {
        double ang = i * Math.PI * 2.0 / Math.max(1, n) + 0.3;
        double r = 16.5 + (i % 3) * 1.8;
        return new BlockPos(CityLayout.cx() + (int) Math.round(Math.cos(ang) * r), GY + 1, CityLayout.cz() + (int) Math.round(Math.sin(ang) * r));
    }

    public static int placeTreeGifts(ServerLevel realm, EventData d) {
        lvl = realm;
        int n = SnowConfig.TREE_GIFTS_COUNT.get();
        for (int i = 0; i < n; i++) {
            BlockPos p = treeGiftPos(i, n);
            set(p.getX(), p.getY(), p.getZ(), ModBlocks.GIFT.get());
            realm.sendParticles(net.minecraft.core.particles.ParticleTypes.FIREWORK, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
        }
        d.giftTotal += n;
        d.setDirty();
        return n;
    }

    public static void placeHiddenGifts(ServerLevel realm, EventData d) {
        lvl = realm;
        removeHiddenGifts(realm, d);
        if (!SnowConfig.ENABLE_HIDDEN_GIFTS.get()) { d.giftTotal = 0; return; }
        int n = Math.min(SnowConfig.HIDDEN_GIFTS.get(), d.giftSpots.size());
        int placed = 0;
        for (int i = 0; i < d.giftSpots.size() && placed < n; i++) {
            BlockPos p = BlockPos.of(d.giftSpots.get(i));
            if (!realm.getBlockState(p).isAir()) continue;
            set(p.getX(), p.getY(), p.getZ(), ModBlocks.GIFT.get());
            placed++;
        }
        d.giftTotal = placed;
        d.setDirty();
    }

    public static void removeHiddenGifts(ServerLevel realm, EventData d) {
        lvl = realm;
        for (long l : d.giftSpots) {
            BlockPos p = BlockPos.of(l);
            if (realm.getBlockState(p).is(ModBlocks.GIFT.get())) set(p.getX(), p.getY(), p.getZ(), Blocks.AIR);
        }
        for (int i = 0; i < 64; i++) {
            BlockPos p = treeGiftPos(i, 64);
            if (realm.getBlockState(p).is(ModBlocks.GIFT.get())) set(p.getX(), p.getY(), p.getZ(), Blocks.AIR);
        }
        int n = SnowConfig.TREE_GIFTS_COUNT.get();
        for (int i = 0; i < n; i++) {
            BlockPos p = treeGiftPos(i, n);
            if (realm.getBlockState(p).is(ModBlocks.GIFT.get())) set(p.getX(), p.getY(), p.getZ(), Blocks.AIR);
        }
    }

    // =====================================================================  ратуша и часы

    private static void hall(int cx, int cz) {
        Houses.Style st = new Houses.Style(25, 18, Blocks.STONE_BRICKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS,
                Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Houses.DINING, Blocks.RED_CARPET);
        Ctx body = new Ctx(lvl, cx - 12, cz + CityLayout.HALL_Z, 0);
        Houses.build(body, st, p -> data.giftSpots.add(p.asLong()));

        Ctx t = new Ctx(lvl, cx, cz + CityLayout.HALL_Z, 0);
        int top = 46;
        // очищаем объём башни и строим стены
        for (int u = -5; u <= 5; u++)
            for (int v = 0; v <= 10; v++)
                for (int y = 1; y <= top + 8; y++) t.set(u, y, v, Blocks.AIR);
        for (int u = -5; u <= 5; u++)
            for (int v = 0; v <= 10; v++) {
                boolean edge = u == -5 || u == 5 || v == 0 || v == 10;
                if (!edge) continue;
                boolean corner = (u == -5 || u == 5) && (v == 0 || v == 10);
                for (int y = 1; y <= top; y++) {
                    if (v == 10 && y <= 12 && Math.abs(u) < 5) continue; // проход в зал
                    if (corner) t.set(u, y, v, Blocks.DEEPSLATE_BRICKS);
                    else if (y % 9 == 0) t.set(u, y, v, Blocks.POLISHED_ANDESITE);
                    else t.set(u, y, v, (u + v + y) % 7 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
                }
            }
        // карниз
        for (int u = -6; u <= 6; u++) for (int v = -1; v <= 11; v++) {
            boolean edge = u == -6 || u == 6 || v == -1 || v == 11;
            if (edge) t.set(u, top + 1, v, Blocks.GOLD_BLOCK);
        }
        // главный вход: арка 3x3 перед залом
        for (int u = -1; u <= 1; u++) for (int y = 1; y <= 3; y++) t.set(u, y, 0, Blocks.AIR);
        t.stair(-1, 3, 0, Blocks.STONE_BRICK_STAIRS, Direction.EAST, true);
        t.stair(1, 3, 0, Blocks.STONE_BRICK_STAIRS, Direction.WEST, true);
        t.set(-2, 1, -1, Blocks.SPRUCE_FENCE); t.lantern(-2, 2, -1, false);
        t.set(2, 1, -1, Blocks.SPRUCE_FENCE); t.lantern(2, 2, -1, false);

        // этажи башни с лестницей-лазом
        for (int floor : new int[]{20, 30}) {
            for (int u = -4; u <= 4; u++) for (int v = 1; v <= 9; v++) t.set(u, floor, v, Blocks.DARK_OAK_PLANKS);
        }
        for (int y = 13; y <= top; y++) {
            t.set(0, y, 9, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.NORTH));
        }
        for (int y = 13; y <= top - 2; y += 6) t.lantern(0, y + 4, 7, false);

        // циферблат на фасаде (v = 0)
        int cy = CityLayout.CLOCK_CENTER_Y, R = CityLayout.CLOCK_RADIUS;
        for (int dx = -R; dx <= R; dx++)
            for (int dy = -R; dy <= R; dy++) {
                double d = Math.hypot(dx, dy);
                if (d > R + 0.3) continue;
                Block b = d >= R - 1.0 ? Blocks.GOLD_BLOCK : Blocks.WHITE_CONCRETE;
                t.set(dx, cy + dy, 0, b);
            }
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6.0;
            int hx = (int) Math.round(Math.sin(a) * 5.0), hy = (int) Math.round(Math.cos(a) * 5.0);
            t.set(hx, cy + hy, 0, Blocks.BLACK_CONCRETE);
            if (i % 3 == 0) {
                int hx2 = (int) Math.round(Math.sin(a) * 4.0), hy2 = (int) Math.round(Math.cos(a) * 4.0);
                t.set(hx2, cy + hy2, 0, Blocks.BLACK_CONCRETE);
            }
        }
        // подсветка циферблата
        t.set(0, cy, -1, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        t.set(-4, cy, -1, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        t.set(4, cy, -1, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        t.set(0, cy - 8, -2, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        t.set(0, cy + 8, -2, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));

        // шпиль: ступенчатая крыша
        for (int k = 0; k <= 5; k++) {
            int y = top + 1 + k;
            for (int u = -5 + k; u <= 5 - k; u++)
                for (int v = k; v <= 10 - k; v++) {
                    boolean edge = u == -5 + k || u == 5 - k || v == k || v == 10 - k;
                    if (!edge) continue;
                    boolean cornerUV = (u == -5 + k || u == 5 - k) && (v == k || v == 10 - k);
                    if (cornerUV) t.set(u, y, v, Blocks.DEEPSLATE_TILES);
                    else if (v == k) t.stair(u, y, v, Blocks.DEEPSLATE_TILE_STAIRS, Direction.NORTH, false);
                    else if (v == 10 - k) t.stair(u, y, v, Blocks.DEEPSLATE_TILE_STAIRS, Direction.SOUTH, false);
                    else if (u == -5 + k) t.stair(u, y, v, Blocks.DEEPSLATE_TILE_STAIRS, Direction.WEST, false);
                    else t.stair(u, y, v, Blocks.DEEPSLATE_TILE_STAIRS, Direction.EAST, false);
                }
        }
        for (int y = top + 7; y <= top + 9; y++) t.set(0, y, 5, Blocks.GOLD_BLOCK);
        t.set(0, top + 10, 5, Blocks.SEA_LANTERN);
        t.set(0, top + 11, 5, Blocks.LIGHTNING_ROD);
        // флаги по бокам и красные ленты
        for (int side : new int[]{-8, 8}) {
            for (int y = 1; y <= 10; y++) t.set(side, y, -3, Blocks.SPRUCE_FENCE);
            t.set(side, 11, -3, Blocks.SEA_LANTERN);
            for (int y = 6; y <= 9; y++) t.set(side + (side > 0 ? -1 : 1), y, -3, y % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL);
        }
        // гирлянда из лампочек вдоль карниза башни
        for (int u = -6; u <= 6; u++) t.set(u, top, -1, u % 2 == 0 ? Blocks.SEA_LANTERN : Blocks.SHROOMLIGHT);
    }

    // ---- часы: надпись-сущность

    private static Entity findClock(ServerLevel realm) {
        if (clockId != null) {
            Entity e = realm.getEntity(clockId);
            if (e != null && !e.isRemoved()) return e;
        }
        for (Entity e : realm.getAllEntities()) {
            if (e.getTags().contains(TAG_CLOCK)) {
                clockId = e.getUUID();
                return e;
            }
        }
        return null;
    }

    public static void ensureClock(ServerLevel realm) {
        if (findClock(realm) != null) return;
        spawnClock(realm, "Снежный предел", "white");
    }

    private static void spawnClock(ServerLevel realm, String text, String color) {
        var pos = CityLayout.clockTextPos();
        try {
            String json = clockJson(text, color);
            String snbt = "{id:\"minecraft:text_display\",Tags:[\"" + TAG_CLOCK + "\"],"
                    + "billboard:\"vertical\",background:0,alignment:\"center\",line_width:400,shadow:1b,"
                    + "brightness:{sky:15,block:15},view_range:8.0f,"
                    + "transformation:{left_translation:[0f,0f,0f],right_translation:[0f,0f,0f],"
                    + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[4.2f,4.2f,4.2f]}}";
            CompoundTag t = TagParser.parseTag(snbt);
            t.putString("text", json);
            ListTag p = new ListTag();
            p.add(DoubleTag.valueOf(pos.x));
            p.add(DoubleTag.valueOf(pos.y - 0.5));
            p.add(DoubleTag.valueOf(pos.z));
            t.put("Pos", p);
            Entity e = EntityType.loadEntityRecursive(t, realm, en -> en);
            if (e != null) {
                realm.addFreshEntity(e);
                clockId = e.getUUID();
                lastClockText = text;
            }
        } catch (Exception ex) {
            SnowRealmMod.LOGGER.error("[SnowRealm] Не удалось создать часы", ex);
        }
    }

    private static String clockJson(String text, String color) {
        ChatFormatting f = "gold".equals(color) ? ChatFormatting.GOLD : ChatFormatting.WHITE;
        return Component.Serializer.toJson(Component.literal(text).withStyle(f, ChatFormatting.BOLD));
    }

    public static void setClock(ServerLevel realm, String text, String color) {
        String key = text + "|" + color;
        if (key.equals(lastClockText)) return;
        Entity e = findClock(realm);
        if (e == null) {
            spawnClock(realm, text, color);
            lastClockText = key;
            return;
        }
        try {
            CompoundTag t = new CompoundTag();
            e.saveWithoutId(t);
            t.putString("text", clockJson(text, color));
            e.load(t);
            lastClockText = key;
        } catch (Exception ex) {
            SnowRealmMod.LOGGER.error("[SnowRealm] Не удалось обновить часы", ex);
        }
    }

    // =====================================================================  постепенное «разгорание» площади

    private static boolean cellExists(int i, int j) {
        return Math.hypot(i * 9, j * 9) <= 46.0;
    }

    private static int cellStage(int i, int j) {
        return 1 + Math.floorMod(i * 3 + j * 5, 4);
    }

    public static void brighten(ServerLevel realm, int stage) {
        lvl = realm;
        int cx = CityLayout.cx(), cz = CityLayout.cz();
        for (int i = -5; i <= 5; i++)
            for (int j = -5; j <= 5; j++) {
                if (!cellExists(i, j) || Math.hypot(i * 9, j * 9) < 20) continue;
                BlockPos p = new BlockPos(cx + i * 9, GY + 7, cz + j * 9);
                boolean want = stage > 0 && cellStage(i, j) <= stage;
                BlockState cur = realm.getBlockState(p);
                if (want && cur.isAir()) {
                    set(p.getX(), p.getY(), p.getZ(), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
                } else if (!want && cur.is(Blocks.LIGHT)) set(p.getX(), p.getY(), p.getZ(), Blocks.AIR);
            }
        // после завершения праздника: гасим свет и возвращаем гирлянды к «выключенному» виду
        if (stage == 0) {
            for (int[] g : garland()) {
                BlockPos p = new BlockPos(cx + g[0], GY + g[1], cz + g[2]);
                if (realm.getBlockState(p).is(LIT[g[3]])) set(p.getX(), p.getY(), p.getZ(), DULL[g[3]]);
            }
        }
    }

    // =====================================================================  дома

    private static void house(int cx, int cz, int angle, int radius, int styleIdx) {
        Houses.Style st = Houses.STYLES[styleIdx];
        double rad = Math.toRadians(angle);
        int X = cx + (int) Math.round(Math.cos(rad) * radius), Z = cz + (int) Math.round(Math.sin(rad) * radius);
        // фасад должен смотреть на центр
        int rot;
        double dx = Math.cos(rad), dz = Math.sin(rad);
        if (Math.abs(dx) > Math.abs(dz)) rot = dx > 0 ? 3 : 1;
        else rot = dz > 0 ? 0 : 2;
        int cu = st.w() / 2, cv = st.d() / 2;
        int ox, oz;
        switch (rot) {
            case 0 -> { ox = X - cu; oz = Z - cv; }
            case 1 -> { ox = X + cv; oz = Z - cu; }
            case 2 -> { ox = X + cu; oz = Z + cv; }
            default -> { ox = X - cv; oz = Z + cu; }
        }
        Ctx c = new Ctx(lvl, ox, oz, rot);
        Houses.build(c, st, p -> data.giftSpots.add(p.asLong()));
    }

    // =====================================================================  каток

    private static void rink(int cx, int cz) {
        int x0 = cx + 43, z0 = cz - 30;
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = -8; dz <= 8; dz++) {
                double e = (dx * dx) / 144.0 + (dz * dz) / 64.0;
                if (e > 1.0) continue;
                if (e > 0.82) {
                    set(x0 + dx, GY, z0 + dz, Blocks.SPRUCE_PLANKS);
                    set(x0 + dx, GY + 1, z0 + dz, Blocks.SPRUCE_FENCE);
                    if ((dx + dz) % 4 == 0) set(x0 + dx, GY + 2, z0 + dz, Blocks.LANTERN);
                } else set(x0 + dx, GY, z0 + dz, e < 0.15 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
            }
        // проход к площади
        set(x0 - 11, GY + 1, z0, Blocks.AIR);
        set(x0 - 12, GY + 1, z0, Blocks.AIR);
        // скамейки и ёлочка на льду
        for (int s = -1; s <= 1; s += 2) {
            for (int k = -2; k <= 2; k++) {
                if (Math.abs(k) == 2) continue;
                set(x0 + k, GY + 1, z0 + s * 10, Blocks.SPRUCE_STAIRS.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.StairBlock.FACING, s > 0 ? Direction.NORTH : Direction.SOUTH));
            }
        }
        for (int y = 1; y <= 5; y++) set(x0, GY + y, z0, Blocks.SPRUCE_LOG);
        for (int y = 2; y <= 4; y++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++)
            if ((a != 0 || b != 0) && y < 5) set(x0 + a, GY + y, z0 + b, Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        set(x0, GY + 6, z0, Blocks.GLOWSTONE);
        spot(x0 + 3, GY + 1, z0 + 4);
        lampPost(x0 - 14, z0 - 6, 4);
        lampPost(x0 - 14, z0 + 6, 4);
    }

    // =====================================================================  палатки, снеговики, лёд, скамейки

    private static void stallsAndProps(int cx, int cz) {
        // палатки по кругу
        for (int i = 0; i < 10; i++) {
            double ang = Math.toRadians(i * 36 + 18);
            int x = cx + (int) Math.round(Math.cos(ang) * 34), z = cz + (int) Math.round(Math.sin(ang) * 34);
            if (Math.abs(x - cx) < 6 && z < cz - 28) continue; // не закрываем проход от места прибытия
            stall(x, z, i);
        }
        // снеговики
        for (int i = 0; i < 12; i++) {
            double ang = Math.toRadians(i * 30 + 7);
            int x = cx + (int) Math.round(Math.cos(ang) * 26), z = cz + (int) Math.round(Math.sin(ang) * 26);
            snowman(x, z, i);
        }
        // скамейки с фонарями
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(i * 45 + 22);
            int x = cx + (int) Math.round(Math.cos(ang) * 29), z = cz + (int) Math.round(Math.sin(ang) * 29);
            bench(x, z, cx, cz);
        }
        // ледяные скульптуры
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(i * 45);
            int x = cx + (int) Math.round(Math.cos(ang) * 38), z = cz + (int) Math.round(Math.sin(ang) * 38);
            iceSpire(x, z, i);
        }
        // снежные скульптуры-сердца и ледяной фонтан
        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(i * 90 + 45);
            int x = cx + (int) Math.round(Math.cos(ang) * 24), z = cz + (int) Math.round(Math.sin(ang) * 24);
            snowHeap(x, z);
        }
    }

    private static void stall(int x, int z, int idx) {
        Block roof1 = idx % 2 == 0 ? Blocks.RED_WOOL : Blocks.BLUE_WOOL;
        Block[] goods = {Blocks.SHROOMLIGHT, Blocks.HAY_BLOCK, Blocks.CAKE, Blocks.HONEY_BLOCK, Blocks.RED_GLAZED_TERRACOTTA};
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            set(x + dx, GY, z + dz, Blocks.SPRUCE_PLANKS);
            set(x + dx, GY + 4, z + dz, (dx + dz & 1) == 0 ? roof1 : Blocks.WHITE_WOOL);
            set(x + dx, GY + 5, z + dz, Blocks.SNOW);
        }
        for (int sx : new int[]{-2, 2}) for (int sz : new int[]{-2, 2}) for (int y = 1; y <= 3; y++) set(x + sx, GY + y, z + sz, Blocks.SPRUCE_FENCE);
        for (int dx = -1; dx <= 1; dx++) {
            set(x + dx, GY + 1, z + 1, Blocks.SPRUCE_SLAB);
            set(x + dx, GY + 2, z + 1, goods[(dx + idx + 5) % goods.length]);
            set(x + dx, GY + 3, z - 2, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        }
        set(x, GY + 1, z - 1, Blocks.BARREL);
        set(x - 1, GY + 1, z - 1, Blocks.CHEST);
        set(x + 1, GY + 1, z - 1, Blocks.CRAFTING_TABLE);
        spot(x, GY + 2, z - 1);
    }

    private static void snowman(int x, int z, int idx) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(x + dx, GY + 1, z + dz, Blocks.SNOW_BLOCK);
        set(x, GY + 2, z, Blocks.SNOW_BLOCK);
        set(x + 1, GY + 2, z, Blocks.SNOW_BLOCK);
        set(x - 1, GY + 2, z, Blocks.SNOW_BLOCK);
        set(x, GY + 3, z, Blocks.SNOW_BLOCK);
        set(x + 2, GY + 3, z, Blocks.OAK_FENCE);
        set(x - 2, GY + 3, z, Blocks.OAK_FENCE);
        set(x, GY + 4, z, Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(net.minecraft.world.level.block.CarvedPumpkinBlock.FACING, Direction.from2DDataValue(idx % 4)));
        set(x, GY + 5, z, Blocks.BLACK_CARPET);
        set(x + 1, GY + 3, z, idx % 2 == 0 ? Blocks.RED_WOOL : Blocks.GREEN_WOOL);
        set(x - 1, GY + 3, z, idx % 2 == 0 ? Blocks.RED_WOOL : Blocks.GREEN_WOOL);
        if (idx % 3 == 0) spot(x + 2, GY + 1, z + 2);
    }

    private static void bench(int x, int z, int cx, int cz) {
        Direction f = Math.abs(x - cx) > Math.abs(z - cz) ? (x > cx ? Direction.WEST : Direction.EAST) : (z > cz ? Direction.NORTH : Direction.SOUTH);
        Direction side = f.getClockWise();
        for (int k = -1; k <= 1; k++)
            set(x + side.getStepX() * k, GY + 1, z + side.getStepZ() * k, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, f));
        lampPost(x + side.getStepX() * 3, z + side.getStepZ() * 3, 3);
        set(x - f.getStepX(), GY + 1, z - f.getStepZ(), Blocks.SPRUCE_TRAPDOOR);
    }

    private static void iceSpire(int x, int z, int idx) {
        int h = 5 + idx % 3;
        for (int y = 1; y <= h; y++) set(x, GY + y, z, y % 2 == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (Math.abs(dx) + Math.abs(dz) == 1) {
            set(x + dx, GY + 1, z + dz, Blocks.PACKED_ICE);
            set(x + dx, GY + 2, z + dz, Blocks.BLUE_ICE);
            set(x + dx * 2, GY + 1, z + dz * 2, Blocks.ICE);
        }
        set(x, GY + h + 1, z, Blocks.SEA_LANTERN);
        set(x + 1, GY + 3, z + 1, Blocks.AMETHYST_CLUSTER.defaultBlockState());
    }

    private static void snowHeap(int x, int z) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int h = 3 - Math.max(Math.abs(dx), Math.abs(dz));
            for (int y = 1; y <= h; y++) set(x + dx, GY + y, z + dz, Blocks.SNOW_BLOCK);
        }
        set(x, GY + 4, z, Blocks.RED_CONCRETE);
        set(x - 1, GY + 3, z, Blocks.RED_CONCRETE);
        set(x + 1, GY + 3, z, Blocks.RED_CONCRETE);
        spot(x, GY + 5, z);
    }

    // =====================================================================  фонари вдоль дорог

    private static void lampsAndRing(int cx, int cz) {
        // кольцо фонарей по краю площади
        for (int a = 0; a < 48; a++) {
            double ang = Math.toRadians(a * 7.5);
            int x = cx + (int) Math.round(Math.cos(ang) * 40), z = cz + (int) Math.round(Math.sin(ang) * 40);
            lampPost(x, z, 4);
            // гирлянды из фонарей между столбами
            double ang2 = Math.toRadians(a * 7.5 + 3.75);
            int x2 = cx + (int) Math.round(Math.cos(ang2) * 40), z2 = cz + (int) Math.round(Math.sin(ang2) * 40);
            set(x2, GY + 5, z2, a % 2 == 0 ? Blocks.SEA_LANTERN : Blocks.SHROOMLIGHT);
        }
        // фонари вдоль кольцевой дороги
        for (int a = 0; a < 60; a++) {
            double ang = Math.toRadians(a * 6);
            int x = cx + (int) Math.round(Math.cos(ang) * 77), z = cz + (int) Math.round(Math.sin(ang) * 77);
            lampPost(x, z, 3);
        }
        // вдоль радиальных дорог
        for (int[] a : new int[][]{{0, 0}, {90, 0}, {180, 0}, {270, 0}, {45, 0}, {135, 0}, {225, 0}, {315, 0}}) {
            for (int r = 46; r <= 74; r += 7) {
                double ang = Math.toRadians(a[0]);
                double px = -Math.sin(ang) * 3, pz = Math.cos(ang) * 3;
                int x = cx + (int) Math.round(Math.cos(ang) * r + px), z = cz + (int) Math.round(Math.sin(ang) * r + pz);
                lampPost(x, z, 3);
            }
        }
    }

    // =====================================================================  холмы по краям мира

    public static int hillHeightAt(int x, int z) { return hillHeight(x, z); }

    private static int hillHeight(int x, int z) {
        double r = Math.hypot(x - CityLayout.cx(), z - CityLayout.cz());
        if (r < 94) return 0;
        double t = Math.min(1.0, (r - 94.0) / 40.0);
        double base = Math.pow(t, 1.5) * 24.0;
        double noise = Math.sin(x * 0.13) * Math.sin(z * 0.11) * 3.0 + Math.sin(x * 0.05 + z * 0.07) * 4.0 + Math.sin((x - z) * 0.21) * 1.5;
        double h = base + noise * Math.min(1.0, t * 1.5);
        return (int) Math.max(0, Math.round(h));
    }

    private static void hills(int cx, int cz, int z1, int z2) {
        for (int dz = z1; dz < z2; dz++)
            for (int dx = -140; dx <= 140; dx++) {
                int x = cx + dx, z = cz + dz;
                int h = hillHeight(x, z);
                for (int y = 1; y <= h; y++) set(x, GY + y, z, y < h - 2 ? Blocks.STONE : Blocks.SNOW_BLOCK);
            }
    }

    // =====================================================================  лес

    private static void forest(int cx, int cz, int seed) {
        RandomSource r = RandomSource.create(1000 + seed);
        for (int i = 0; i < 14; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double rad = 93 + r.nextDouble() * 28;
            int x = cx + (int) Math.round(Math.cos(ang) * rad), z = cz + (int) Math.round(Math.sin(ang) * rad);
            spruce(x, z, 7 + r.nextInt(8), r);
        }
        // редкие ёлки между кольцами домов (в промежутках без построек)
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(r.nextInt(360));
            double rad = 70 + r.nextDouble() * 3;
            // кольцевая дорога на 75: оставляем ёлки только вне дороги и вне радиальных дорог
            int x = cx + (int) Math.round(Math.cos(ang) * rad), z = cz + (int) Math.round(Math.sin(ang) * rad);
            if (Math.abs(x - cx) < 10 || Math.abs(z - cz) < 10) continue;
            if (lvl.getBlockState(new BlockPos(x, GY + 1, z)).isAir() && lvl.getBlockState(new BlockPos(x, GY, z)).is(Blocks.SNOW_BLOCK))
                spruce(x, z, 5 + r.nextInt(4), r);
        }
    }

    private static void spruce(int x, int z, int h, RandomSource r) {
        int y0 = surface(x, z);
        for (int y = 1; y <= h; y++) set(x, y0 + y, z, Blocks.SPRUCE_LOG);
        BlockState lv = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        for (int y = 3; y <= h + 1; y++) {
            int rad = Math.max(0, (int) Math.round((h + 1 - y) * 0.42 + ((y % 2 == 0) ? 0.6 : 0.0)));
            rad = Math.min(rad, 4);
            for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
                if (dx * dx + dz * dz > rad * rad + 1 || (dx == 0 && dz == 0 && y <= h)) continue;
                set(x + dx, y0 + y, z + dz, r.nextInt(10) == 0 ? Blocks.SNOW_BLOCK.defaultBlockState() : lv);
            }
        }
        set(x, y0 + h + 2, z, Blocks.SNOW);
        if (r.nextInt(5) == 0) set(x + 1, y0 + h / 2, z + 1, Blocks.LANTERN);
        if (r.nextInt(30) == 0) spot(x + 2, y0 + 1, z);
    }

    private static void outskirtsDetails(int cx, int cz) {
        // дальние огоньки на холмах: «домики с окнами» и костры у подножья
        RandomSource r = RandomSource.create(4242);
        for (int i = 0; i < 24; i++) {
            double ang = Math.toRadians(i * 15 + r.nextInt(8));
            int x = cx + (int) Math.round(Math.cos(ang) * 108), z = cz + (int) Math.round(Math.sin(ang) * 108);
            int y0 = surface(x, z);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 2; y++) set(x + dx, y0 + y, z + dz, Blocks.SPRUCE_PLANKS);
            set(x, y0 + 3, z, Blocks.SPRUCE_PLANKS);
            set(x + 1, y0 + 2, z, Blocks.YELLOW_STAINED_GLASS);
            set(x, y0 + 4, z, Blocks.SNOW);
            set(x - 1, y0 + 3, z, Blocks.SPRUCE_SLAB);
            set(x + 2, y0 + 1, z, Blocks.LANTERN);
        }
    }
}
