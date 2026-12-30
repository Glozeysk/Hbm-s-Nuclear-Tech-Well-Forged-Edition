package com.hbm.inventory.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.forgefluid.FFUtils;
import com.hbm.inventory.container.ContainerMachineGasWell;
import com.hbm.lib.RefStrings;
import com.hbm.tileentity.machine.TileEntityMachineGasWell;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

public class GUIMachineGasWell extends GuiInfoContainer {

	private static final ResourceLocation TEXTURE = new ResourceLocation(RefStrings.MODID + ":textures/gui/gas_well.png");
	private final TileEntityMachineGasWell well;

	public GUIMachineGasWell(InventoryPlayer invPlayer, TileEntityMachineGasWell well) {
		super(new ContainerMachineGasWell(invPlayer, well));
		this.well = well;
		this.xSize = 176;
		this.ySize = 168;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		super.drawScreen(mouseX, mouseY, partialTicks);

		FFUtils.renderTankInfo(this, mouseX, mouseY, guiLeft + 44, guiTop + 17, 16, 52, well.tank);
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 8, guiTop + 17, 16, 34, well.power, well.getMaxPower());
		this.drawCustomInfoStat(mouseX, mouseY, guiLeft + 23, guiTop + 15, 12, 12, mouseX, mouseY,
				new String[] { I18n.format("gasWell.status." + well.warning) });
		super.renderHoveredToolTip(mouseX, mouseY);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		String name = well.hasCustomInventoryName() ? well.getInventoryName() : I18n.format(well.getInventoryName());
		this.fontRenderer.drawString(name, this.xSize / 2 - this.fontRenderer.getStringWidth(name) / 2, 6, 4210752);
		this.fontRenderer.drawString(I18n.format("container.inventory"), 8, this.ySize - 96 + 2, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		super.drawDefaultBackground();
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		int powerFill = (int) well.getPowerScaled(34);
		if(powerFill > 0) {
			drawTexturedModalRect(guiLeft + 8, guiTop + 17 + 34 - powerFill, 176, 34 - powerFill, 16, powerFill);
		}

		int lampX = 24 + Math.max(0, Math.min(2, well.warning)) * 8;
		drawTexturedModalRect(guiLeft + 25, guiTop + 17, 176 + lampX, 40, 8, 8);

		FFUtils.drawLiquid(well.tank, guiLeft, guiTop, zLevel, 16, 52, 44, 97);
	}
}
