package dev.firefly.module;

import net.minecraft.client.render.Frustum;

/** A module that draws in the world. Called every frame while the module is on. */
public interface WorldOverlay {
	void drawWorld(Frustum frustum, float tickProgress);
}
