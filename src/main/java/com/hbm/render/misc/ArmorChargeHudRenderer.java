package com.hbm.render.misc;

import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.main.MainRegistry;
import com.hbm.render.ArmorOverlayRenderer;

import api.hbm.energy.IBatteryItem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Compact power-armor charge readout shown on the left side of the screen
 * while a powered helmet is equipped. Each armor piece is shown as an icon
 * with its charge percentage; the accent strip on the left uses the helmet
 * overlay colour.
 */
@SideOnly(Side.CLIENT)
public class ArmorChargeHudRenderer {

	private static final EntityEquipmentSlot[] SLOTS = {
			EntityEquipmentSlot.HEAD,
			EntityEquipmentSlot.CHEST,
			EntityEquipmentSlot.LEGS,
			EntityEquipmentSlot.FEET
	};

	private static final int PANEL_X = 5;
	private static final int ROW_HEIGHT = 18;
	private static final int PANEL_WIDTH = 48;

	private static Item lastLoggedHelmet;

	@SubscribeEvent
	public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
		if(event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
			return;
		}

		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.player;

		if(player == null || mc.gameSettings.hideGUI || player.isSpectator()) {
			return;
		}

		ItemStack helmet = player.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
		if(helmet.isEmpty() || !(helmet.getItem() instanceof ArmorFSBPowered)) {
			lastLoggedHelmet = null;
			return;
		}

		ScaledResolution resolution = event.getResolution();
		int baseColor = toBarColor(ArmorOverlayRenderer.getOverlayColor(helmet));
		int panelY = resolution.getScaledHeight() / 4;
		int panelHeight = SLOTS.length * ROW_HEIGHT + 6;

		boolean log = helmet.getItem() != lastLoggedHelmet;
		StringBuilder logLine = log ? new StringBuilder("[ArmorHUD] helmet=")
				.append(helmet.getItem().getRegistryName())
				.append(" color=#").append(String.format("%06X", baseColor)) : null;

		GlStateManager.pushMatrix();
		GlStateManager.enableBlend();
		GlStateManager.disableDepth();
		GlStateManager.depthMask(false);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

		// Accent strip to the left of the icon/percentage window.
		Gui.drawRect(PANEL_X - 4, panelY, PANEL_X - 2, panelY + panelHeight, 0xCC000000 | baseColor);

		// Small window with the armor pieces.
		Gui.drawRect(PANEL_X + 2, panelY + 2, PANEL_X + PANEL_WIDTH + 2, panelY + panelHeight + 2, 0x44000000);
		Gui.drawRect(PANEL_X, panelY, PANEL_X + PANEL_WIDTH, panelY + panelHeight, 0xC0101010);
		Gui.drawRect(PANEL_X, panelY, PANEL_X + PANEL_WIDTH, panelY + 1, 0x33FFFFFF);
		Gui.drawRect(PANEL_X, panelY + panelHeight - 1, PANEL_X + PANEL_WIDTH, panelY + panelHeight, 0x22000000);

		RenderItem itemRenderer = mc.getRenderItem();

		for(int i = 0; i < SLOTS.length; i++) {
			EntityEquipmentSlot slot = SLOTS[i];
			ItemStack stack = player.getItemStackFromSlot(slot);
			int rowY = panelY + 3 + i * ROW_HEIGHT;

			IBatteryItem battery = stack.getItem() instanceof IBatteryItem ? (IBatteryItem) stack.getItem() : null;
			long charge = 0L;
			long maxCharge = 0L;

			if(battery != null) {
				charge = Math.max(0L, battery.getCharge(stack));
				maxCharge = Math.max(1L, battery.getMaxCharge(stack));
			}

			float fraction = maxCharge > 0L ? Math.min(1.0F, Math.max(0.0F, (float) ((double) charge / (double) maxCharge))) : 0.0F;
			String text = battery == null ? "—" : Math.round(fraction * 100.0F) + "%";

			if(log) {
				logLine.append(' ').append(slot.name()).append('=').append(text);
			}

			int iconX = PANEL_X + 5;

			if(stack.isEmpty()) {
				Gui.drawRect(iconX, rowY, iconX + 16, rowY + 16, 0x40000000);
			} else {
				GlStateManager.enableTexture2D();
				RenderHelper.enableGUIStandardItemLighting();
				itemRenderer.renderItemIntoGUI(stack, iconX, rowY);
				RenderHelper.disableStandardItemLighting();
				GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
				GlStateManager.enableBlend();
				GlStateManager.enableTexture2D();
			}

			int textX = PANEL_X + 5 + 16 + 3;
			mc.fontRenderer.drawStringWithShadow(text, textX, rowY + 4, battery == null ? 0xFF777777 : 0xFFF2F2F2);

			if(i < SLOTS.length - 1) {
				Gui.drawRect(PANEL_X + 4, rowY + ROW_HEIGHT - 1, PANEL_X + PANEL_WIDTH - 4, rowY + ROW_HEIGHT, 0x22FFFFFF);
			}
		}

		if(log) {
			lastLoggedHelmet = helmet.getItem();
			MainRegistry.logger.info(logLine.toString());
		}

		GlStateManager.enableTexture2D();
		GlStateManager.enableAlpha();
		GlStateManager.depthMask(true);
		GlStateManager.enableDepth();
		GlStateManager.disableBlend();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.popMatrix();
	}

	/** Keeps very dark overlay colours (T-51, Fau) readable in the HUD. */
	private static int toBarColor(float[] color) {
		float r = clamp(color[0]);
		float g = clamp(color[1]);
		float b = clamp(color[2]);
		float max = Math.max(r, Math.max(g, b));

		if(max < 0.42F) {
			float blend = (0.42F - max) / 0.42F * 0.52F;
			r += (1.0F - r) * blend;
			g += (1.0F - g) * blend;
			b += (1.0F - b) * blend;
		}

		return (toByte(r) << 16) | (toByte(g) << 8) | toByte(b);
	}

	private static float clamp(float value) {
		return Math.max(0.0F, Math.min(1.0F, value));
	}

	private static int toByte(float value) {
		return Math.round(clamp(value) * 255.0F);
	}
}
