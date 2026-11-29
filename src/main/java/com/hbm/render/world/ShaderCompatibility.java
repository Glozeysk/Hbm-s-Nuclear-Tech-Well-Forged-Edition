package com.hbm.render.world;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * OptiFine/shader-pack programs often ignore fixed-function state such as
 * glBlendColor and GL_LINES. The placement preview is a UI-like overlay, so
 * temporarily switch back to the fixed-function pipeline and restore the
 * shader program afterwards.
 */
@SideOnly(Side.CLIENT)
public final class ShaderCompatibility {

	private ShaderCompatibility() {
	}

	public static int beginFixedFunction() {
		int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		if(previous != 0) {
			OpenGlHelper.glUseProgram(0);
		}
		return previous;
	}

	public static void endFixedFunction(int previous) {
		if(previous != 0) {
			OpenGlHelper.glUseProgram(previous);
		}
	}
}
