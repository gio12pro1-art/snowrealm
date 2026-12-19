package ru.otherworld.snowrealm;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    private ModBlocks() {}

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, SnowRealmMod.MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, SnowRealmMod.MOD_ID);

    public static final RegistryObject<Block> ALTAR = BLOCKS.register("snow_altar",
            () -> new AltarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SNOW).strength(5.0f, 1200.0f).lightLevel(s -> 8)));

    public static final RegistryObject<Block> PORTAL = BLOCKS.register("snow_portal",
            () -> new PortalBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.ICE).noCollission().noOcclusion().noLootTable()
                    .strength(-1.0f, 3600000.0f).lightLevel(s -> 11).pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Block> GIFT = BLOCKS.register("gift",
            () -> new GiftBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED).strength(1.0f).lightLevel(s -> 3)));

    public static final RegistryObject<Item> ALTAR_ITEM = ITEMS.register("snow_altar",
            () -> new BlockItem(ALTAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> GIFT_ITEM = ITEMS.register("gift",
            () -> new BlockItem(GIFT.get(), new Item.Properties()));
}
