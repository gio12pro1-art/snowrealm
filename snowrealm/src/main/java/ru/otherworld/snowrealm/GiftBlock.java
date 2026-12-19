package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Подарок, который можно найти. Блок остаётся на месте, но каждый игрок
 * может забрать награду из конкретного подарка только один раз (учёт по UUID в EventData).
 */
public class GiftBlock extends Block {
    public GiftBlock(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) return InteractionResult.PASS;

        if (!SnowConfig.ENABLE_HIDDEN_GIFTS.get()) {
            sp.displayClientMessage(Component.literal("Подарки сейчас отключены."), true);
            return InteractionResult.SUCCESS;
        }

        EventData d = EventData.get(level.getServer());
        Set<Long> mine = d.found.computeIfAbsent(sp.getUUID(), k -> new HashSet<>());
        if (!mine.add(pos.asLong())) {
            sp.displayClientMessage(Msg.line("Этот подарок вы уже открывали."), true);
            return InteractionResult.SUCCESS;
        }
        d.setDirty();

        List<Rewards.Reward> table = Rewards.parse(SnowConfig.HIDDEN_GIFT_REWARDS.get());
        Rewards.Reward r = Rewards.pickWeighted(table, level.random);
        String what = "сюрприз";
        if (r != null) {
            ItemStack s = Rewards.stack(r);
            what = s.getHoverName().getString() + " x" + s.getCount();
            Rewards.give(sp, s);
        }

        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                12, 0.4, 0.4, 0.4, 0.05);
        sl.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.4f);

        int total = Math.max(d.giftTotal, mine.size());
        sp.displayClientMessage(Msg.line("Подарок найден: " + what + "  (" + mine.size() + " из " + total + ")"), false);
        return InteractionResult.SUCCESS;
    }
}
