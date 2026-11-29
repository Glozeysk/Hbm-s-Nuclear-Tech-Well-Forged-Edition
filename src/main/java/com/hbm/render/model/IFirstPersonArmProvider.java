package com.hbm.render.model;

import net.minecraft.util.EnumHandSide;
import net.minecraft.util.ResourceLocation;

/**
 * Implemented by armor chest models that can render a single arm for the
 * first-person view without drawing the rest of the chest model.
 */
public interface IFirstPersonArmProvider {

	/**
	 * Texture to use for the first-person arm, or null to use the armor's
	 * regular chest texture.
	 */
	default ResourceLocation getFirstPersonArmTexture() {
		return null;
	}

	void renderFirstPersonArm(EnumHandSide side, float scale);
}
