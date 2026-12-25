package dev.firefly.mixin;

import dev.firefly.module.ModuleManager;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game calls this every frame while it collects world overlays, even with debug views off. */
@Mixin(DebugRenderer.class)
public abstract class DebugRendererMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void firefly$drawBoxes(Frustum frustum, double cameraX, double cameraY, double cameraZ,
			float tickProgress, CallbackInfo ci) {
		ModuleManager.HIGHLIGHTER.drawBoxes(frustum, tickProgress);
	}
}
