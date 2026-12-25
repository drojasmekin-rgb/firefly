package dev.firefly.mixin;

import dev.firefly.module.ModuleManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives highlighted entities the vanilla glowing outline, in our colour. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "updateRenderState", at = @At("TAIL"))
	private void firefly$applyGlow(Entity entity, EntityRenderState state, float tickProgress, CallbackInfo ci) {
		int color = ModuleManager.HIGHLIGHTER.glowColor(entity);
		if (color != 0) {
			state.outlineColor = color;
		}
	}
}
