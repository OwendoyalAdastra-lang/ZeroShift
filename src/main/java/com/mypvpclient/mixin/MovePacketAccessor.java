package com.mypvpclient.mixin;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Movement look is stored in protected final fields. Silent anti-aim writes them in place. */
@Mixin(ServerboundMovePlayerPacket.class)
public interface MovePacketAccessor {
	@Mutable
	@Accessor("yRot")
	void setYRot(float yRot);

	@Mutable
	@Accessor("xRot")
	void setXRot(float xRot);
}
