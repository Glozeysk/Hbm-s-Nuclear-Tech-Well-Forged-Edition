package com.hbm.render.item.weapon;

import org.lwjgl.opengl.GL11;

import com.hbm.main.ResourceManager;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.TEISRBase;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

/**
 * Schrabidium Revolver ("FFI Viper Ultra") rendered with a converted TaCZ Chiappa Rhino model recolored to
 * schrabidium blue. Model groups: Body, Cylinder, Hammer, Trigger.
 */
public class ItemRenderWeaponSchrabidiumRevolver extends TEISRBase {

	public static final float CYLINDER_X = 0.0F;
	public static final float CYLINDER_Y = 0.10947F;
	public static final float CYLINDER_Z = 0.06013F;
	public static final float HAMMER_X = 0.0F;
	public static final float HAMMER_Y = 0.12891F;
	public static final float HAMMER_Z = 0.12109F;
	public static final float TRIGGER_X = 0.0F;
	public static final float TRIGGER_Y = 0.03364F;
	public static final float TRIGGER_Z = 0.00270F;

	/** Renders the animated revolver in model space: muzzle along -Z, +Y up, grip near (0, -0.1, 0.18). */
	public static void renderAnimated(double cylinder, double hammer, double trigger) {
		Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.schrabidium_revolver_tex);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		ResourceManager.schrabidium_revolver.renderPart("Body");

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(CYLINDER_X, CYLINDER_Y, CYLINDER_Z);
			GlStateManager.rotate((float) cylinder, 0.0F, 0.0F, 1.0F);
			GlStateManager.translate(-CYLINDER_X, -CYLINDER_Y, -CYLINDER_Z);
			ResourceManager.schrabidium_revolver.renderPart("Cylinder");
		} finally {
			GlStateManager.popMatrix();
		}

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(HAMMER_X, HAMMER_Y, HAMMER_Z);
			GlStateManager.rotate((float) (hammer * 30.0D), 1.0F, 0.0F, 0.0F);
			GlStateManager.translate(-HAMMER_X, -HAMMER_Y, -HAMMER_Z);
			ResourceManager.schrabidium_revolver.renderPart("Hammer");
		} finally {
			GlStateManager.popMatrix();
		}

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(TRIGGER_X, TRIGGER_Y, TRIGGER_Z);
			GlStateManager.rotate((float) (-trigger * 18.0D), 1.0F, 0.0F, 0.0F);
			GlStateManager.translate(-TRIGGER_X, -TRIGGER_Y, -TRIGGER_Z);
			ResourceManager.schrabidium_revolver.renderPart("Trigger");
		} finally {
			GlStateManager.popMatrix();
		}
		GlStateManager.shadeModel(GL11.GL_FLAT);
	}

	@Override
	public void renderByItem(ItemStack stack) {
		if(type == null) return;
		GL11.glPushMatrix();
		GlStateManager.enableCull();
		GlStateManager.enableRescaleNormal();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

		double cylinder = 0.0D;
		double hammer = 0.0D;
		double trigger = 0.0D;

		switch(type) {
		case FIRST_PERSON_RIGHT_HAND:
			cylinder = HbmAnimations.getRelevantTransformation("REV_CYLINDER", EnumHand.MAIN_HAND)[0];
			hammer = HbmAnimations.getRelevantTransformation("REV_HAMMER", EnumHand.MAIN_HAND)[0];
			trigger = HbmAnimations.getRelevantTransformation("REV_TRIGGER", EnumHand.MAIN_HAND)[0];
			GL11.glTranslated(0.406, -0.464, -1.189);
			GL11.glRotated(-4, 0, 1, 0);
			GL11.glRotated(2, 1, 0, 0);
			GL11.glRotated(-3, 0, 0, 1);
			GL11.glScaled(1.131, 1.131, 1.131);
			break;
		case FIRST_PERSON_LEFT_HAND:
			cylinder = HbmAnimations.getRelevantTransformation("REV_CYLINDER", EnumHand.OFF_HAND)[0];
			hammer = HbmAnimations.getRelevantTransformation("REV_HAMMER", EnumHand.OFF_HAND)[0];
			trigger = HbmAnimations.getRelevantTransformation("REV_TRIGGER", EnumHand.OFF_HAND)[0];
			GL11.glTranslated(-0.406, -0.464, -1.189);
			GL11.glRotated(4, 0, 1, 0);
			GL11.glRotated(2, 1, 0, 0);
			GL11.glRotated(3, 0, 0, 1);
			GL11.glScaled(1.131, 1.131, 1.131);
			break;
		case THIRD_PERSON_RIGHT_HAND:
		case THIRD_PERSON_LEFT_HAND:
			GL11.glTranslated(type == TransformType.THIRD_PERSON_RIGHT_HAND ? 0.24 : -0.24, 0.02, 0.12);
			GL11.glRotated(4, 1, 0, 0);
			GL11.glScaled(0.65, 0.65, 0.65);
			break;
		case HEAD:
		case FIXED:
		case GROUND:
		case GUI:
			GlStateManager.enableLighting();
			GL11.glTranslatef(0.5F, 0.5F, 0.0F);
			GL11.glScaled(0.72, 0.72, 0.72);
			GL11.glRotated(-90, 0, 1, 0);
			GL11.glRotated(-16, 1, 0, 0);
			GL11.glRotated(-12, 0, 0, 1);
			GL11.glTranslatef(0.0F, 0.0136F, 0.1156F);
			break;
		default:
			break;
		}

		renderAnimated(cylinder, hammer, trigger);

		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.enableCull();
		GL11.glPopMatrix();
	}
}
