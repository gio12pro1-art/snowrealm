package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Алтарь в обычном мире. Пока ивент открыт, над ним стоит столб портала (2 блока).
 * Алтари регистрируются в EventData, и менеджер сам открывает и закрывает их портал.
 */
public class AltarBlock extends Block {
    public AltarBlock(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        EventData d = EventData.get(level.getServer());
        if (d.accessOpen) {
            Portals.setOpen(level, pos, true);
            player.displayClientMessage(Msg.line("Портал в «Снежный предел» открыт! Шагните в него."), true);
        } else {
            Portals.setOpen(level, pos, false);
            player.displayClientMessage(Msg.line("Портал спит. Дождитесь начала праздника."), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (level.isClientSide || old.is(this)) return;
        EventData d = EventData.get(level.getServer());
        GlobalPos gp = GlobalPos.of(level.dimension(), pos.immutable());
        if (!d.altars.contains(gp)) {
            d.altars.add(gp);
            d.setDirty();
        }
        Portals.setOpen(level, pos, d.accessOpen);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            EventData d = EventData.get(level.getServer());
            if (d.altars.remove(GlobalPos.of(level.dimension(), pos.immutable()))) d.setDirty();
            Portals.setOpen(level, pos, false);
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
