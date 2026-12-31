package com.hbm.render.item;

import org.lwjgl.opengl.GL11;

import com.hbm.main.ResourceManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.item.ItemStack;

/**
 * Gas well item renderer using the same hand/slot transforms as the diesel generator.
 */
public class ItemRenderGasWell extends ItemRenderBase {

	@Override
	public boolean useIdentityTransform() {
		return true;
	}

	@Override
	public void renderByItem(ItemStack stack) {
		if(type == null) {
			type = TransformType.NONE;
		}

		GlStateManager.pushMatrix();
		GlStateManager.enableCull();

		switch(type) {
		case FIRST_PERSON_RIGHT_HAND:
			firstPersonRight();
			renderModel();
			break;
		case FIRST_PERSON_LEFT_HAND:
			firstPersonLeft();
			renderModel();
			break;
		case THIRD_PERSON_RIGHT_HAND:
			thirdPersonRight();
			renderModel();
			break;
		case THIRD_PERSON_LEFT_HAND:
			thirdPersonLeft();
			renderModel();
			break;
		case HEAD:
			head();
			renderModel();
			break;
		case GROUND:
			ground();
			renderModel();
			break;
		case FIXED:
			fixed();
			renderModel();
			break;
		case GUI:
			GlStateManager.enableLighting();
			gui();
			GL11.glTranslated(0, -2.5D, 0);
			GL11.glScaled(5, 5, 5);
			renderModel();
			break;
		case NONE:
			break;
		}

		GlStateManager.popMatrix();
		type = null;
	}

	private void renderModel() {
		GL11.glScaled(2, 2, 2);
		GlStateManager.disableCull();
		GlStateManager.shadeModel(GL11.GL_FLAT);
		Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.gas_well_tex);
		ResourceManager.gas_well.renderPart("gas_well");
		ResourceManager.gas_well.renderPart("wheel");

		GlStateManager.pushMatrix();
		try {
			GL11.glTranslated(0.0D, 0.5D, 0.0D);
			GlStateManager.shadeModel(GL11.GL_SMOOTH);
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.pipe_neo_tex);
			ResourceManager.pipe_neo.renderPart("pX");
			ResourceManager.pipe_neo.renderPart("nY");
			ResourceManager.pipe_neo.renderPart("npn");
			ResourceManager.pipe_neo.renderPart("npp");
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.shadeModel(GL11.GL_FLAT);
			GlStateManager.popMatrix();
		}
		GlStateManager.enableCull();
	}

	private void firstPersonRight() {
		GL11.glTranslated(0.5D, 0.5D, 0.5D);
		GL11.glRotated(45, 0, 1, 0);
		GL11.glScaled(0.4D, 0.4D, 0.4D);
		GL11.glTranslated(0, -0.3D, 0);
		GL11.glScaled(1.5D, 1.5D, 1.5D);
		GL11.glRotated(50, 0, 1, 0);
		GL11.glRotated(335, 0, 0, 1);
		GL11.glTranslated(-0.9375D, -0.0625D, 0);
		GL11.glTranslated(0.5D, 0.25D, 0);
		GL11.glScaled(0.25D, 0.25D, 0.25D);
		GL11.glRotated(90, 0, 1, 0);
	}

	private void firstPersonLeft() {
		GL11.glTranslated(0.5D, 0.5D, 0.5D);
		GL11.glRotated(-45, 0, 1, 0);
		GL11.glScaled(0.4D, 0.4D, 0.4D);
		GL11.glTranslated(0, -0.3D, 0);
		GL11.glScaled(1.5D, 1.5D, 1.5D);
		GL11.glRotated(-50, 0, 1, 0);
		GL11.glRotated(-335, 0, 0, 1);
		GL11.glTranslated(0.9375D, -0.0625D, 0);
		GL11.glTranslated(-0.5D, 0.25D, 0);
		GL11.glScaled(0.25D, 0.25D, 0.25D);
		GL11.glRotated(-90, 0, 1, 0);
	}

	private void thirdPersonRight() {
		GL11.glTranslated(0.4375D, 0.375D, 1.125D);
		GL11.glRotated(180, 0, 1, 0);
		GL11.glRotated(90, 1, 0, 0);
		GL11.glTranslated(0.1875D, 0.625D, -0.125D);
		GL11.glScaled(0.375D, 0.375D, 0.375D);
		GL11.glRotated(60, 0, 0, 1);
		GL11.glRotated(-90, 1, 0, 0);
		GL11.glRotated(20, 0, 0, 1);
		GL11.glTranslated(0, -0.3D, 0);
		GL11.glScaled(1.5D, 1.5D, 1.5D);
		GL11.glRotated(50, 0, 1, 0);
		GL11.glRotated(335, 0, 0, 1);
		GL11.glTranslated(-0.9375D, -0.0625D, 0);
		GL11.glTranslated(0.5D, 0.25D, 0);
		GL11.glScaled(0.25D, 0.25D, 0.25D);
	}

	private void thirdPersonLeft() {
		GL11.glTranslated(0.5625D, 0.375D, 1.125D);
		GL11.glRotated(180, 0, 1, 0);
		GL11.glRotated(90, 1, 0, 0);
		GL11.glTranslated(-0.1875D, 0.625D, -0.125D);
		GL11.glScaled(0.375D, 0.375D, 0.375D);
		GL11.glRotated(-60, 0, 0, 1);
		GL11.glRotated(-90, 1, 0, 0);
		GL11.glRotated(-20, 0, 0, 1);
		GL11.glTranslated(0, -0.3D, 0);
		GL11.glScaled(1.5D, 1.5D, 1.5D);
		GL11.glRotated(-50, 0, 1, 0);
		GL11.glRotated(-335, 0, 0, 1);
		GL11.glTranslated(0.9375D, -0.0625D, 0);
		GL11.glTranslated(-0.5D, 0.25D, 0);
		GL11.glScaled(0.25D, 0.25D, 0.25D);
	}

	private void head() {
		GL11.glTranslated(0.5D, 0.5D, 0.5D);
		GL11.glScaled(1.6D, -1.6D, -1.6D);
		GL11.glRotated(180, 0, 1, 0);
		GL11.glTranslated(0, 0.25D, 0);
		GL11.glTranslated(0, -0.3D, 0);
		GL11.glScaled(1.5D, 1.5D, 1.5D);
		GL11.glRotated(50, 0, 1, 0);
		GL11.glRotated(335, 0, 0, 1);
		GL11.glTranslated(-0.9375D, -0.0625D, 0);
		GL11.glTranslated(0.5D, 0.25D, 0);
		GL11.glScaled(0.25D, 0.25D, 0.25D);
	}

	private void ground() {
		GL11.glTranslated(0.5D, 0.25D, 0.5D);
		GL11.glScaled(0.1875D, 0.1875D, 0.1875D);
		GL11.glRotated(90, 0, 1, 0);
	}

	private void fixed() {
		GL11.glTranslated(0.5D, 0.34D, 0.53125D);
		GL11.glRotated(-90, 0, 1, 0);
		GL11.glScaled(0.375D, 0.375D, 0.375D);
	}

	private void gui() {
		GL11.glTranslated(0.5D, 0.375D, 0);
		GL11.glRotated(30, 1, 0, 0);
		GL11.glRotated(225, 0, 1, 0);
		GL11.glScaled(0.0625D, 0.0625D, 0.0625D);
	}
}
