package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.function.Consumer;

/** Дома с интерьерами. Постройка строится в локальных координатах Ctx (вход со стороны -v). */
public final class Houses {
    private Houses() {}

    public static final int HOME = 0, COZY = 1, DINING = 2, WORKSHOP = 3, INN = 4, SHOP = 5, POST = 6;

    public record Style(int w, int d, Block wall, Block beam, Block floor, Block roof, Block cap, int kind, Block carpet) {}

    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    public static final Style[] STYLES = {
            new Style(9, 9, Blocks.WHITE_TERRACOTTA, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
                    Blocks.RED_NETHER_BRICK_STAIRS, Blocks.RED_NETHER_BRICKS, HOME, Blocks.RED_CARPET),
            new Style(7, 9, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS,
                    Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICKS, COZY, Blocks.GREEN_CARPET),
            new Style(11, 9, Blocks.BIRCH_PLANKS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.SPRUCE_PLANKS,
                    Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS, DINING, Blocks.WHITE_CARPET),
            new Style(13, 11, Blocks.RED_TERRACOTTA, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS,
                    Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS, WORKSHOP, Blocks.RED_CARPET),
            new Style(11, 13, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
                    Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS, INN, Blocks.BROWN_CARPET),
            new Style(9, 9, Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.STRIPPED_BIRCH_LOG, Blocks.BIRCH_PLANKS,
                    Blocks.PRISMARINE_BRICK_STAIRS, Blocks.PRISMARINE_BRICKS, SHOP, Blocks.BLUE_CARPET),
            new Style(9, 9, Blocks.ORANGE_TERRACOTTA, Blocks.DARK_OAK_LOG, Blocks.OAK_PLANKS,
                    Blocks.BRICK_STAIRS, Blocks.BRICKS, POST, Blocks.RED_CARPET),
    };

    public static void build(Ctx c, Style s, Consumer<BlockPos> giftSpot) {
        int w = s.w(), d = s.d(), h = 4;
        int mid = w / 2;

        // фундамент, пол и очистка объёма
        for (int u = -2; u <= w + 1; u++)
            for (int v = -2; v <= d + 1; v++) {
                boolean inside = u >= 0 && u < w && v >= 0 && v < d;
                c.set(u, 0, v, inside ? s.floor() : Blocks.STONE_BRICKS);
                for (int y = 1; y <= h + 1 + (w + 1) / 2 + 4; y++) c.set(u, y, v, Blocks.AIR);
            }
        // крыльцо и дорожка к входу
        for (int u = mid - 1; u <= mid + 1; u++) {
            c.set(u, 0, -1, Blocks.STONE_BRICKS);
            c.set(u, 0, -2, Blocks.STONE_BRICK_SLAB);
        }

        // стены
        for (int u = 0; u < w; u++)
            for (int v = 0; v < d; v++) {
                boolean edge = u == 0 || u == w - 1 || v == 0 || v == d - 1;
                if (!edge) continue;
                boolean corner = (u == 0 || u == w - 1) && (v == 0 || v == d - 1);
                for (int y = 1; y <= h; y++) {
                    if (corner) c.log(u, y, v, s.beam(), Direction.Axis.Y);
                    else if (y == 1) c.set(u, y, v, Blocks.STONE_BRICKS);
                    else if ((u % 4 == 0 || v % 4 == 0) && (y == 2 || y == 3)) c.log(u, y, v, s.beam(), Direction.Axis.Y);
                    else c.set(u, y, v, s.wall());
                }
                if (!corner) c.log(u, h, v, s.beam(), u == 0 || u == w - 1 ? Direction.Axis.Z : Direction.Axis.X);
            }

        // окна (по два блока в высоту) и цветочные ящики под ними
        for (int v = 2; v < d - 2; v += 3) {
            if (v == d - 1) continue;
            window(c, 0, v);
            window(c, w - 1, v);
        }
        for (int u = 2; u < w - 2; u += 3) {
            if (Math.abs(u - mid) > 0) window(c, u, d - 1);
            if (Math.abs(u - mid) > 1) window(c, u, 0);
        }
        // дверь
        c.set(mid, 1, 0, Blocks.AIR);
        c.set(mid, 2, 0, Blocks.AIR);
        c.door(mid, 1, 0, Blocks.SPRUCE_DOOR, S);
        c.lantern(mid - 2, 3, -1, false);
        c.lantern(mid + 2, 3, -1, false);
        c.set(mid - 2, 2, -1, Blocks.SPRUCE_FENCE);
        c.set(mid + 2, 2, -1, Blocks.SPRUCE_FENCE);
        c.set(mid - 2, 1, -1, Blocks.SPRUCE_FENCE);
        c.set(mid + 2, 1, -1, Blocks.SPRUCE_FENCE);

        roof(c, s, w, d, h);
        chimneyAndFireplace(c, w, d, h);
        decor(c, s, w, d, h, giftSpot);

        // гирлянды из фонарей под свесами крыши
        for (int v = 0; v < d; v += 2) {
            c.lantern(-1, h, v, true);
            c.lantern(w, h, v, true);
        }
        // сугробы вокруг дома
        for (int u = -2; u <= w + 1; u++) {
            c.set(u, 1, -3, Blocks.SNOW);
            c.set(u, 1, d + 2, Blocks.SNOW);
        }
    }

    private static void window(Ctx c, int u, int v) {
        c.set(u, 2, v, Blocks.GLASS_PANE);
        c.set(u, 3, v, Blocks.GLASS_PANE);
    }

    private static void roof(Ctx c, Style s, int w, int d, int h) {
        for (int j = 0; ; j++) {
            int uL = -1 + j, uR = w - j, y = h + 1 + j;
            if (uL > uR) break;
            for (int v = -1; v <= d; v++) {
                if (uL == uR) {
                    c.set(uL, y, v, s.cap());
                    c.set(uL, y + 1, v, Blocks.SNOW);
                } else {
                    c.stair(uL, y, v, s.roof(), W, false);
                    c.stair(uR, y, v, s.roof(), E, false);
                }
            }
            // фронтоны (треугольники над торцевыми стенами)
            if (uL < uR) {
                for (int u = uL + 1; u <= uR - 1; u++) {
                    c.set(u, y, 0, s.wall());
                    c.set(u, y, d - 1, s.wall());
                }
            }
            if (j == 1 || j == 2) {
                int cu = (w - 1) / 2;
                c.set(cu, y, 0, Blocks.GLASS_PANE);
                c.set(cu, y, d - 1, Blocks.GLASS_PANE);
            }
        }
        // снежные шапки на скатах
        for (int j = 0; ; j++) {
            int uL = -1 + j, uR = w - j, y = h + 1 + j;
            if (uL >= uR) break;
            for (int v = -1; v <= d; v++) {
                c.set(uL, y + 1, v, Blocks.SNOW);
                c.set(uR, y + 1, v, Blocks.SNOW);
            }
        }
        // подвесные фонари под коньком
        int cu = (w - 1) / 2;
        int ridgeY = h + 1 + (w + 1) / 2;
        for (int v = 2; v < d - 1; v += 3) c.lantern(cu, ridgeY - 1, v, true);
    }

    private static void chimneyAndFireplace(Ctx c, int w, int d, int h) {
        int u = 1, v = d - 2;
        c.fill(0, 1, d - 3, 2, 2, d - 1, Blocks.STONE_BRICKS);
        c.set(u, 1, v, Blocks.AIR);
        c.set(u, 2, v, Blocks.AIR);
        c.campfire(u, 1, v, N);
        c.set(u, 1, v - 1, Blocks.STONE_BRICK_STAIRS);
        c.stair(u, 1, v - 1, Blocks.STONE_BRICK_STAIRS, N, false);
        c.stair(u + 1, 1, v, Blocks.STONE_BRICK_STAIRS, W, false);
        int top = h + 6;
        for (int y = 3; y <= top; y++) c.set(u, y, v, Blocks.BRICKS);
        c.set(u, top + 1, v, Blocks.BRICK_SLAB);
        c.set(u, 3, v - 1, Blocks.SPRUCE_SLAB);
        c.candle(u + 1, 2, v, Blocks.RED_CANDLE, 3);
    }

    // ------------------------------------------------------------------ интерьеры

    private static void decor(Ctx c, Style s, int w, int d, int h, Consumer<BlockPos> spot) {
        int mid = w / 2;
        // ковёр и тёплые светильники у входа
        for (int u = 2; u <= w - 3; u++)
            for (int v = 2; v <= d - 4; v++) c.set(u, 1, v, s.carpet());
        c.set(mid, 1, 1, Blocks.RED_CARPET);
        c.lantern(1, 1, 1, false);
        c.lantern(w - 2, 1, 1, false);

        // ёлочка в правом заднем углу
        smallTree(c, w - 3, d - 3);
        giftPile(c, w - 5, d - 3, spot);
        giftPile(c, w - 3, d - 5, spot);

        switch (s.kind()) {
            case HOME -> {
                table(c, mid, d / 2, 3, 1);
                bookshelf(c, 1, 1, 3, Direction.EAST);
                c.bed(w - 2, 1, 2, Blocks.RED_BED, S);
                c.set(w - 2, 1, 5, Blocks.CHEST);
                wreath(c, mid, 3, d - 2);
            }
            case COZY -> {
                c.bed(1, 1, 3, Blocks.GREEN_BED, S);
                c.bed(w - 2, 1, 3, Blocks.WHITE_BED, S);
                c.set(1, 1, 2, Blocks.BARREL);
                c.set(w - 2, 1, 2, Blocks.BARREL);
                c.candle(1, 2, 2, Blocks.WHITE_CANDLE, 2);
                c.candle(w - 2, 2, 2, Blocks.RED_CANDLE, 2);
                table(c, mid, d / 2 + 1, 1, 1);
                bookshelf(c, 1, 5, 1, Direction.EAST);
            }
            case DINING -> {
                for (int u = 3; u <= w - 4; u++) {
                    c.slab(u, 2, d / 2, Blocks.SPRUCE_SLAB, false);
                    c.set(u, 1, d / 2, Blocks.SPRUCE_FENCE);
                    c.stair(u, 1, d / 2 - 1, Blocks.OAK_STAIRS, S, false);
                    c.stair(u, 1, d / 2 + 1, Blocks.OAK_STAIRS, N, false);
                    if (u % 2 == 1) c.candle(u, 3, d / 2, u % 4 == 1 ? Blocks.RED_CANDLE : Blocks.YELLOW_CANDLE, 2);
                }
                c.set(mid, 3, d / 2, Blocks.CAKE);
                c.set(4, 1, d - 2, Blocks.SMOKER);
                c.set(5, 1, d - 2, Blocks.CAULDRON);
                c.set(6, 1, d - 2, Blocks.BARREL);
                c.set(w - 2, 1, 1, Blocks.BARREL);
                bookshelf(c, w - 2, 3, 3, Direction.SOUTH);
            }
            case WORKSHOP -> workshop(c, s, w, d, spot);
            case INN -> inn(c, s, w, d);
            case SHOP -> shop(c, s, w, d, spot);
            case POST -> post(c, s, w, d);
            default -> { }
        }
        spot.accept(c.p(2, 1, 1));
        spot.accept(c.p(w - 2, 1, d - 2));
    }

    private static void workshop(Ctx c, Style s, int w, int d, Consumer<BlockPos> spot) {
        int mid = w / 2;
        c.set(2, 1, 2, Blocks.CRAFTING_TABLE);
        c.set(3, 1, 2, Blocks.ANVIL);
        c.set(4, 1, 2, Blocks.GRINDSTONE);
        c.set(5, 1, 2, Blocks.LOOM);
        c.set(6, 1, 2, Blocks.STONECUTTER);
        c.set(7, 1, 2, Blocks.CARTOGRAPHY_TABLE);
        Block[] boxes = {Blocks.RED_CONCRETE, Blocks.LIME_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.PURPLE_CONCRETE};
        for (int i = 0; i < 4; i++) {
            int u = 4 + i;
            if (u == 8) continue;
            c.set(u, 1, d - 2, boxes[i]);
            c.set(u, 2, d - 2, Blocks.WHITE_WOOL);
            c.set(u, 1, d - 3, boxes[(i + 1) % 4]);
            spot.accept(c.p(u, 3, d - 2));
        }
        // конвейер подарков
        for (int v = 4; v <= d - 5; v++) {
            c.set(mid, 1, v, Blocks.POLISHED_BLACKSTONE_SLAB);
            if (v % 2 == 0) c.set(mid, 2, v, Blocks.LIME_CONCRETE);
        }
        c.set(mid, 1, 3, Blocks.CHEST);
        c.set(w - 2, 1, 4, Blocks.TRAPPED_CHEST);
        c.set(w - 2, 1, 6, Blocks.TRAPPED_CHEST);
        bookshelf(c, 1, 4, 3, Direction.EAST);
        // подвешенные гирлянды
        for (int u = 2; u < w - 2; u += 2) c.lantern(u, 4, d / 2, true);
    }

    private static void inn(Ctx c, Style s, int w, int d) {
        int mid = w / 2;
        // стойка
        for (int u = 2; u <= w - 3; u++) {
            c.stair(u, 1, 3, Blocks.DARK_OAK_STAIRS, N, true);
            c.set(u, 1, 4, Blocks.DARK_OAK_PLANKS);
        }
        c.set(2, 1, 5, Blocks.BARREL);
        c.set(w - 3, 1, 5, Blocks.BARREL);
        c.set(mid, 1, 5, Blocks.BREWING_STAND);
        c.set(mid - 1, 1, 5, Blocks.CAULDRON);
        c.set(mid + 1, 1, 5, Blocks.BARREL);
        for (int u = 3; u <= w - 4; u += 2) c.candle(u, 2, 4, Blocks.ORANGE_CANDLE, 3);
        // столики в зале
        table(c, 3, 7, 1, 1);
        table(c, w - 4, 7, 1, 1);
        // номера: кровати за перегородкой
        for (int v = 8; v < d - 2; v += 3) {
            c.bed(1, 1, v, v % 2 == 0 ? Blocks.RED_BED : Blocks.BLUE_BED, S);
            c.bed(w - 2, 1, v, v % 2 == 0 ? Blocks.GREEN_BED : Blocks.YELLOW_BED, S);
            c.set(2, 1, v, Blocks.BARREL);
            c.set(w - 3, 1, v, Blocks.BARREL);
        }
        c.set(mid, 1, d - 2, Blocks.CHEST);
        for (int u = 2; u < w - 2; u += 3) c.lantern(u, 4, 8, true);
    }

    private static void shop(Ctx c, Style s, int w, int d, Consumer<BlockPos> spot) {
        int mid = w / 2;
        for (int u = 3; u <= w - 4; u++) {
            c.stair(u, 1, 3, Blocks.BIRCH_STAIRS, N, true);
            if (u % 2 == 1) c.candle(u, 2, 3, u % 4 == 1 ? Blocks.RED_CANDLE : Blocks.GREEN_CANDLE, 4);
        }
        Block[] balls = {Blocks.SHROOMLIGHT, Blocks.SEA_LANTERN, Blocks.OCHRE_FROGLIGHT,
                Blocks.PEARLESCENT_FROGLIGHT, Blocks.VERDANT_FROGLIGHT, Blocks.GLOWSTONE};
        for (int v = 1; v <= 5; v++) {
            for (int side = 0; side < 2; side++) {
                int u = side == 0 ? 1 : w - 2;
                c.set(u, 1, v, Blocks.BIRCH_PLANKS);
                c.set(u, 2, v, balls[(v + side) % balls.length]);
                c.slab(u, 3, v, Blocks.BIRCH_SLAB, false);
                c.set(u, 4, v, balls[(v + side + 3) % balls.length]);
            }
        }
        spot.accept(c.p(1, 5, 3));
        spot.accept(c.p(w - 2, 5, 3));
        c.set(mid, 1, d - 4, Blocks.WHITE_CONCRETE);
        c.set(mid, 2, d - 4, Blocks.RED_WOOL);
        c.set(mid, 3, d - 4, Blocks.GOLD_BLOCK);
        spot.accept(c.p(mid, 4, d - 4));
    }

    private static void post(Ctx c, Style s, int w, int d) {
        int mid = w / 2;
        for (int u = 2; u <= w - 3; u++) c.stair(u, 1, 3, Blocks.DARK_OAK_STAIRS, N, true);
        c.set(mid, 2, 3, Blocks.LECTERN);
        for (int u = 3; u <= 4; u++) {
            c.set(u, 1, d - 2, Blocks.BARREL);
            c.set(u, 2, d - 2, Blocks.BOOKSHELF);
            c.set(u, 3, d - 2, Blocks.BOOKSHELF);
        }
        c.set(1, 1, 4, Blocks.LECTERN);
        // красный почтовый ящик для писем Санте
        c.set(w - 2, 1, 1, Blocks.RED_CONCRETE);
        c.set(w - 2, 2, 1, Blocks.RED_CONCRETE);
        c.set(w - 2, 3, 1, Blocks.GOLD_BLOCK);
        c.set(1, 1, 1, Blocks.COMPOSTER);
        c.lantern(mid, 4, d / 2, true);
    }

    // ------------------------------------------------------------------ мебель

    private static void table(Ctx c, int u, int v, int length, int ignored) {
        c.set(u, 1, v, Blocks.SPRUCE_FENCE);
        c.set(u, 2, v, Blocks.SPRUCE_PRESSURE_PLATE);
        c.candle(u, 2, v, Blocks.RED_CANDLE, 2);
        c.stair(u - 1, 1, v, Blocks.SPRUCE_STAIRS, E, false);
        c.stair(u + 1, 1, v, Blocks.SPRUCE_STAIRS, W, false);
        c.stair(u, 1, v - 1, Blocks.SPRUCE_STAIRS, S, false);
        c.stair(u, 1, v + 1, Blocks.SPRUCE_STAIRS, N, false);
    }

    private static void bookshelf(Ctx c, int u, int v, int len, Direction along) {
        for (int i = 0; i < len; i++) {
            int uu = u + (along == E || along == W ? 0 : 0), vv = v + i;
            c.set(uu, 1, vv, Blocks.BOOKSHELF);
            c.set(uu, 2, vv, Blocks.BOOKSHELF);
            c.set(uu, 3, vv, i % 2 == 0 ? Blocks.BOOKSHELF : Blocks.LANTERN);
        }
    }

    private static void wreath(Ctx c, int u, int y, int v) {
        c.set(u, y, v, Blocks.SPRUCE_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        c.candle(u, y + 1, v, Blocks.RED_CANDLE, 1);
    }

    private static void smallTree(Ctx c, int u, int v) {
        for (int y = 1; y <= 4; y++) c.set(u, y, v, Blocks.SPRUCE_LOG);
        for (int du = -1; du <= 1; du++)
            for (int dv = -1; dv <= 1; dv++) {
                if (du == 0 && dv == 0) continue;
                c.leaves(u + du, 2, v + dv, Blocks.SPRUCE_LEAVES);
                c.leaves(u + du, 3, v + dv, Blocks.SPRUCE_LEAVES);
            }
        c.leaves(u + 1, 4, v, Blocks.SPRUCE_LEAVES);
        c.leaves(u - 1, 4, v, Blocks.SPRUCE_LEAVES);
        c.leaves(u, 4, v + 1, Blocks.SPRUCE_LEAVES);
        c.leaves(u, 4, v - 1, Blocks.SPRUCE_LEAVES);
        c.set(u, 5, v, Blocks.GLOWSTONE);
        // гирлянда из светящихся «шаров» на ветвях
        c.set(u + 1, 3, v + 1, Blocks.SHROOMLIGHT);
        c.set(u - 1, 3, v - 1, Blocks.SEA_LANTERN);
        c.set(u - 1, 2, v + 1, Blocks.OCHRE_FROGLIGHT);
        c.set(u + 1, 2, v - 1, Blocks.PEARLESCENT_FROGLIGHT);
    }

    private static void giftPile(Ctx c, int u, int v, Consumer<BlockPos> spot) {
        c.set(u, 1, v, Blocks.RED_CONCRETE);
        c.set(u, 2, v, Blocks.GOLD_BLOCK);
        spot.accept(c.p(u, 3, v));
    }
}
