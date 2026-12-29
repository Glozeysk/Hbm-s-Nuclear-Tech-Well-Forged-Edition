package com.hbm.render.item;

import org.lwjgl.opengl.GL11;

import com.hbm.items.ModItems;
import com.hbm.main.ResourceManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

public class ItemRenderFlamerTank extends TEISRBase {

	private static final float CENTER_X = -0.6F;
	private static final float CENTER_Y = 0.1643F;
	private static final float CENTER_Z = 2.0949F;
	private static final float SCALE = 0.34F;

	@Override
	public void renderByItem(ItemStack stack) {
		GL11.glPushMatrix();
		GlStateManager.enableLighting();
		GlStateManager.disableCull();
		GlStateManager.color(1F, 1F, 1F, 1F);

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
		if(type == TransformType.GUI) {
			GL11.glRotated(25, 1, 0, 0);
			GL11.glRotated(-35, 0, 1, 0);
		}
		GL11.glScalef(SCALE, SCALE, SCALE);
		GL11.glTranslatef(-CENTER_X, -CENTER_Y, -CENTER_Z);

		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		Minecraft.getMinecraft().getTextureManager().bindTexture(getTankTexture(stack.getItem()));
		ResourceManager.flamer.renderPart("Tank");
		Minecraft.getMinecraft().getTextureManager().bindTexture(ResourceManager.flamer_tex);
		ResourceManager.flamer.renderPart("TankCap");
		GlStateManager.shadeModel(GL11.GL_FLAT);

		GlStateManager.enableCull();
		GL11.glPopMatrix();
	}

	private static ResourceLocation getTankTexture(Item item) {
		if(item == ModItems.ammo_fuel_empty) return ResourceManager.flamer_tank_empty;
		if(item == ModItems.ammo_fuel) return ResourceManager.flamer_tank_fuel;
		if(item == ModItems.ammo_fuel_napalm) return ResourceManager.flamer_tank_napalm;
		if(item == ModItems.ammo_fuel_phosphorus) return ResourceManager.flamer_tank_phosphorus;
		if(item == ModItems.ammo_fuel_vaporizer) return ResourceManager.flamer_tank_vaporizer;
		if(item == ModItems.ammo_fuel_gas) return ResourceManager.flamer_tank_chlorine;
		return ResourceManager.flamer_tank_fuel;
	}
}
