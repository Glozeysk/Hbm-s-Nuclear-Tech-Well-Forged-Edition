package com.hbm.render.model;

import net.minecraft.entity.item.EntityArmorStand;
import org.lwjgl.opengl.GL11;

import com.hbm.main.ResourceManager;
import com.hbm.render.loader.ModelRendererObj;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;

public class ModelArmorAJR_B extends ModelArmorBase {
	
	public ModelArmorAJR_B(int type) {
		super(type);
		this.firstPersonArmTexture = ResourceManager.ajr_alpha_arm;

		head = new ModelRendererObj(ResourceManager.armor_ajr, "Head");
		body = new ModelRendererObj(ResourceManager.armor_ajr, "Body");
		leftArm = new ModelRendererObj(ResourceManager.armor_ajr, "LeftArm").setRotationPoint(-5.0F, 2.0F, 0.0F);
		rightArm = new ModelRendererObj(ResourceManager.armor_ajr, "RightArm").setRotationPoint(5.0F, 2.0F, 0.0F);
		leftLeg = new ModelRendererObj(ResourceManager.armor_ajr, "LeftLeg").setRotationPoint(1.9F, 12.0F, 0.0F);
		rightLeg = new ModelRendererObj(ResourceManager.armor_ajr, "RightLeg").setRotationPoint(-1.9F, 12.0F, 0.0F);
		leftFoot = new ModelRendererObj(ResourceManager.armor_ajr, "LeftBoot").setRotationPoint(1.9F, 12.0F, 0.0F);
		rightFoot = new ModelRendererObj(ResourceManager.armor_ajr, "RightBoot").setRotationPoint(-1.9F, 12.0F, 0.0F);
	}

	@Override
	public void render(Entity par1Entity, float par2, float par3, float par4, float par5, float par6, float par7) {
		
		setRotationAngles(par2, par3, par4, par5, par6, par7, par1Entity);

        if (par1Entity instanceof EntityArmorStand stand) {
            head.rotateAngleX = (float) stand.getHeadRotation().getX() * 0.017453292F;
            head.rotateAngleY = (float) stand.getHeadRotation().getY() * 0.017453292F;
            head.rotateAngleZ = (float) stand.getHeadRotation().getZ() * 0.017453292F;
        }

		GL11.glPushMatrix();
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		if(this.isChild) {
			GL11.glScalef(0.75F, 0.75F, 0.75F);
			GL11.glTranslatef(0.0F, 16.0F * par7, 0.0F);
		}
		if(type == 3) {
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.ajr_alpha_helmet);
			head.render(par7*1.01F);
		}
		if(this.isChild) {
			GL11.glScalef(0.75F, 0.75F, 0.75F);
		}
		if(type == 2) {
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.ajr_alpha_chest);
			body.render(par7);
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.ajr_alpha_arm);
			leftArm.render(par7);
			rightArm.render(par7);
		}
		if(type == 1) {
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.ajr_alpha_leg);
			leftLeg.render(par7);
			rightLeg.render(par7);
		}
		if(type == 0) {
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.ajr_alpha_leg);
			leftFoot.render(par7);
			rightFoot.render(par7);
		}
		
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}
}