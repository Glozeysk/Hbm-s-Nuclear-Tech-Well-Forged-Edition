package com.hbm.inventory.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.hbm.forgefluid.FFUtils;
import com.hbm.inventory.FluidCombustionRecipes;
import com.hbm.lib.RefStrings;
import com.hbm.tileentity.turret.TileEntityTurretBaseNT;
import com.hbm.tileentity.turret.TileEntityTurretFritz;
import com.hbm.util.I18nUtil;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

public class GUITurretFritz extends GUITurretBase {
	
	private static ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/weapon/gui_turret_fritz.png");
	private static final int DAMAGE_PLATE_X = 148;
	private static final int DAMAGE_PLATE_Y = 18;
	private static final int DAMAGE_PLATE_W = 24;
	private static final int DAMAGE_PLATE_H = 22;

	public GUITurretFritz(InventoryPlayer invPlayer, TileEntityTurretBaseNT tedf) {
		super(invPlayer, tedf);
	}
	
	@Override
	public void drawScreen(int mouseX, int mouseY, float f) {
		super.drawScreen(mouseX, mouseY, f);
		FFUtils.renderTankInfo(this, mouseX, mouseY, guiLeft + 134, guiTop + 63, 7, 52, ((TileEntityTurretFritz)this.turret).tank);
		drawFuelTooltip(mouseX, mouseY);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		super.drawGuiContainerForegroundLayer(mouseX, mouseY);
		drawDamagePlate(mouseX, mouseY);
	}

	private void drawDamagePlate(int mouseX, int mouseY) {
		TileEntityTurretFritz fritz = (TileEntityTurretFritz) this.turret;
		FluidStack fluidStack = fritz.tank.getFluid();
		Fluid fluid = fluidStack == null ? null : fluidStack.getFluid();
		float damage = TileEntityTurretFritz.getDamageForFluid(fluid);

		int x = DAMAGE_PLATE_X;
		int y = DAMAGE_PLATE_Y;
		boolean hovered = isDamagePlateHovered(mouseX, mouseY);

		int border = hovered ? 0xFFFFC84A : 0xFF6A6A6A;
		drawRect(x, y, x + DAMAGE_PLATE_W, y + DAMAGE_PLATE_H, 0xCC101010);
		drawRect(x, y, x + DAMAGE_PLATE_W, y + 1, border);
		drawRect(x, y + DAMAGE_PLATE_H - 1, x + DAMAGE_PLATE_W, y + DAMAGE_PLATE_H, border);
		drawRect(x, y, x + 1, y + DAMAGE_PLATE_H, border);
		drawRect(x + DAMAGE_PLATE_W - 1, y, x + DAMAGE_PLATE_W, y + DAMAGE_PLATE_H, border);

		String label = I18nUtil.resolveKey("turret.fritz.damage");
		String value = String.format(Locale.ROOT, "%.1f", damage);
		drawCenteredScaled(label, x + DAMAGE_PLATE_W / 2, y + 3, 0xC0C0C0, DAMAGE_PLATE_W - 2);
		drawCenteredScaled(value, x + DAMAGE_PLATE_W / 2, y + 12, damage > 0F ? 0xFFC84A : 0x707070, DAMAGE_PLATE_W - 2);
	}

	private boolean isDamagePlateHovered(int mouseX, int mouseY) {
		int x = guiLeft + DAMAGE_PLATE_X;
		int y = guiTop + DAMAGE_PLATE_Y;
		return mouseX >= x && mouseX < x + DAMAGE_PLATE_W && mouseY >= y && mouseY < y + DAMAGE_PLATE_H;
	}

	private void drawFuelTooltip(int mouseX, int mouseY) {
		if(!isDamagePlateHovered(mouseX, mouseY))
			return;

		TileEntityTurretFritz fritz = (TileEntityTurretFritz) this.turret;
		FluidStack fluidStack = fritz.tank.getFluid();
		Fluid fluid = fluidStack == null ? null : fluidStack.getFluid();

		List<String> lines = new ArrayList<>();
		lines.add("§6" + I18nUtil.resolveKey("turret.fritz.allowed"));
		List<Fluid> allowedFuels = new ArrayList<>(FluidCombustionRecipes.getFlamethrowerFuels());
		allowedFuels.sort(Comparator.comparingDouble(TileEntityTurretFritz::getDamageForFluid));
		for(Fluid allowed : allowedFuels) {
			boolean current = allowed == fluid;
			String name = allowed.getLocalizedName(new FluidStack(allowed, 1));
			String damageText = String.format(Locale.ROOT, "%.1f", TileEntityTurretFritz.getDamageForFluid(allowed));
			lines.add((current ? "§e- §e" : "§7- §f") + name + " §7(" + damageText + ")");
		}
		drawHoveringText(lines, mouseX, mouseY);
	}

	private void drawCenteredScaled(String text, int centerX, int y, int color, int maxWidth) {
		int width = fontRenderer.getStringWidth(text);
		float scale = width > maxWidth ? (float) maxWidth / width : 1F;
		GlStateManager.pushMatrix();
		GlStateManager.translate(centerX - width * scale / 2F, y, 0F);
		GlStateManager.scale(scale, scale, 1F);
		fontRenderer.drawStringWithShadow(text, 0, 0, color);
		GlStateManager.popMatrix();
	}
	
	@Override
	protected void drawGuiContainerBackgroundLayer(float p_146976_1_, int mX, int mY) {
		super.drawGuiContainerBackgroundLayer(p_146976_1_, mX, mY);
		
		FluidTank tank = ((TileEntityTurretFritz)this.turret).tank;
		
		FFUtils.drawLiquid(tank, guiLeft, guiTop, zLevel, 7, 52, 134, 143);
	}
	
	protected ResourceLocation getTexture() {
		return texture;
	}

	@Override
	public void drawAmmo(int mouseX, int mouseY){
	}
}
