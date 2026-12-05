package com.george_vi.electroenergetics.content.resistive_heater;

import com.george_vi.electroenergetics.CEEPackets;
import com.george_vi.electroenergetics.foundation.net.ServerboundPacketPayload;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Клиент -> сервер: новая уставка температуры нагревателя из окна {@link HeaterScreen}. */
public record SetHeaterSetpointPacket(BlockPos pos, int setpoint) implements ServerboundPacketPayload {
    public static final StreamCodec<ByteBuf, SetHeaterSetpointPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetHeaterSetpointPacket::pos,
            ByteBufCodecs.VAR_INT, SetHeaterSetpointPacket::setpoint,
            SetHeaterSetpointPacket::new
    );

    @Override
    public void handle(ServerPlayer player) {
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) >= 8 * 8)
            return;
        if (player.level().getBlockEntity(pos) instanceof ResistiveHeaterBlockEntity be && be.mode != null)
            be.mode.setValue(Mth.clamp(setpoint, 0, 100)); // setValue сам вызывает sendData при изменении
    }

    @Override
    public PacketTypeProvider getTypeProvider() {
        return CEEPackets.SET_HEATER_SETPOINT;
    }
}
