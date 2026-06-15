package dev.drift.mixin;

import dev.drift.inventory.OtherInventoryData;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {

    @Inject(method = "handleOpenScreen", at = @At("RETURN"))
    private void drift$afterOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        OtherInventoryData.onOpenScreen(packet);
    }

    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    private void drift$afterContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        OtherInventoryData.onContainerSetSlot(packet);
    }

    @Inject(method = "handleContainerClose", at = @At("RETURN"))
    private void drift$afterContainerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        OtherInventoryData.onContainerClose(packet);
    }
}
