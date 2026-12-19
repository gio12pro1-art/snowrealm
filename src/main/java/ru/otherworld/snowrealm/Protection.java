package ru.otherworld.snowrealm;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Правила «Снежного предела»: мир нельзя менять, игроки бессмертны, PvP выключен.
 * Правила применяются только в этом измерении, остальной сервер не затрагивается.
 */
@Mod.EventBusSubscriber(modid = SnowRealmMod.MOD_ID)
public final class Protection {
    private Protection() {}

    private static boolean realm(Level l) {
        return l.dimension() == SnowRealmMod.REALM;
    }

    /** Оператор в творческом режиме может править город (если разрешено в конфиге). */
    private static boolean bypass(Player p) {
        return p != null && SnowConfig.ADMIN_BYPASS.get() && p.isCreative() && p.hasPermissions(2);
    }

    /** Блоки, с которыми можно взаимодействовать правой кнопкой. */
    private static boolean interactive(BlockState s) {
        return s.is(ModBlocks.GIFT.get()) || s.is(ModBlocks.PORTAL.get()) || s.is(ModBlocks.ALTAR.get())
                || s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.WOODEN_TRAPDOORS)
                || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WOODEN_BUTTONS);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof Level l && realm(l) && !bypass(e.getPlayer())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof Level l && realm(l)) {
            Entity who = e.getEntity();
            if (!(who instanceof Player p && bypass(p))) e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!realm(e.getLevel()) || bypass(e.getEntity())) return;
        BlockState target = e.getLevel().getBlockState(e.getPos());
        if (interactive(target)) {
            // сам блок использовать можно, но предметом в руке (ведро, огниво) нельзя
            e.setUseItem(Event.Result.DENY);
        } else {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onRightItem(PlayerInteractEvent.RightClickItem e) {
        if (!realm(e.getLevel()) || bypass(e.getEntity())) return;
        ItemStack s = e.getItemStack();
        Item i = s.getItem();
        if (i instanceof BucketItem || i instanceof SpawnEggItem || i == Items.FLINT_AND_STEEL
                || i == Items.FIRE_CHARGE || i == Items.ENDER_PEARL || i == Items.TNT
                || i == Items.ENDER_EYE || i == Items.END_CRYSTAL || i == Items.LAVA_BUCKET) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onLeftBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (realm(e.getLevel()) && !bypass(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEntityUse(PlayerInteractEvent.EntityInteract e) {
        // нельзя открывать инвентари мобов, садиться на лошадей, кормить и т.д.
        if (realm(e.getLevel()) && !bypass(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEntityUseSpecific(PlayerInteractEvent.EntityInteractSpecific e) {
        // подставки для брони (Санта) и прочие сущности: нельзя забирать предметы
        if (realm(e.getLevel()) && !bypass(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate e) {
        if (realm(e.getLevel())) {
            e.getAffectedBlocks().clear();
            e.getAffectedEntities().clear();
        }
    }

    @SubscribeEvent
    public static void onGrief(EntityMobGriefingEvent e) {
        if (e.getEntity() != null && realm(e.getEntity().level())) e.setResult(Event.Result.DENY);
    }

    // ---- защита игроков ----

    private static boolean protectedPlayer(Entity en) {
        return en instanceof ServerPlayer p && realm(p.level());
    }

    @SubscribeEvent
    public static void onAttack(LivingAttackEvent e) {
        if (protectedPlayer(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent e) {
        if (protectedPlayer(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (protectedPlayer(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (protectedPlayer(e.getEntity())) {
            e.setCanceled(true);
            e.getEntity().setHealth(e.getEntity().getMaxHealth());
        }
    }
}
