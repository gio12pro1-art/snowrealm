package ru.otherworld.snowrealm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Невидимо-прозрачное поле портала. Игрок, вошедший в него, переносится туда или обратно. */
public class PortalBlock extends Block {
    public PortalBlock(Properties props) {
        super(props);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || !(entity instanceof ServerPlayer player)) return;
        if (player.getPersistentData().getLong("snowrealm_cd") > player.server.getTickCount()) return;
        player.getPersistentData().putLong("snowrealm_cd", player.server.getTickCount() + 60L);
        Teleporter.use(player);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource r) {
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.END_ROD,
                    pos.getX() + r.nextDouble(), pos.getY() + r.nextDouble(), pos.getZ() + r.nextDouble(),
                    0.0, 0.04, 0.0);
        }
        if (r.nextInt(6) == 0) {
            level.addParticle(ParticleTypes.SNOWFLAKE,
                    pos.getX() + r.nextDouble(), pos.getY() + 1.0, pos.getZ() + r.nextDouble(),
                    0.0, -0.02, 0.0);
        }
    }
}
