package dev.drift.mixin;

import dev.drift.automation.PlayerMovementController;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * KeyboardInput.tick() rebuilds keyPresses from physical keys every frame.
 * Apply automation movement after that so walk overrides actually stick.
 */
@Mixin(KeyboardInput.class)
public class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void drift$applyAutomationMovement(CallbackInfo ci) {
        PlayerMovementController.applyAfterKeyboardTick((KeyboardInput) (Object) this);
    }
}
