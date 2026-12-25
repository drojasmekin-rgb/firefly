package dev.firefly.mixin;

import dev.firefly.module.ModuleManager;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game stops mining whenever the attack button isn't held, so this keeps the builder's mining going. */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
	@Inject(method = "cancelBlockBreaking", at = @At("HEAD"), cancellable = true)
	private void firefly$keepMining(CallbackInfo ci) {
		if (ModuleManager.LITEMATIC_BUILDER.isMining()) {
			ci.cancel();
		}
	}
}
