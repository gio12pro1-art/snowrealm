package ru.otherworld.snowrealm;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(SnowRealmMod.MOD_ID)
public class SnowRealmMod {
    public static final String MOD_ID = "snowrealm";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** Ключ измерения «Снежный предел». Само измерение описано датапаком внутри мода. */
    public static final ResourceKey<Level> REALM =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(MOD_ID, "snow_realm"));

    public SnowRealmMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(bus);
        ModBlocks.ITEMS.register(bus);
        bus.addListener(this::addCreative);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SnowConfig.SPEC, "snowrealm-common.toml");
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ModBlocks.ALTAR_ITEM);
            event.accept(ModBlocks.GIFT_ITEM);
        }
    }
}
