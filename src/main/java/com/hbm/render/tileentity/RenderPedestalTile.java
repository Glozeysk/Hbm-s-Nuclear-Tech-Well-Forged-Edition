package com.hbm.render.tileentity;

import com.hbm.blocks.generic.BlockPedestal.TileEntityPedestal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

public class RenderPedestalTile extends TileEntitySpecialRenderer<TileEntityPedestal> {

	@Override
	public void render(TileEntityPedestal te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
		if (te == null || te.item.isEmpty()) {
			return;
		}

		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.player;
		ItemStack stack = te.item;

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(x + 0.5, y + 1.0, z + 0.5);
			RenderHelper.enableStandardItemLighting();

			double bob = 0.0;
			if (player != null) {
				bob = Math.sin((player.ticksExisted + partialTicks) * 0.1) * 0.0625;
			}

			if (!(stack.getItem() instanceof ItemBlock)) {
				GlStateManager.translate(0.0, 0.25 + bob, 0.0);
				if (player != null) {
					float yaw = player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * partialTicks + 180.0F;
					GlStateManager.rotate(yaw, 0.0F, -1.0F, 0.0F);
				}
				GlStateManager.scale(0.75, 0.75, 0.75);
			} else {
				GlStateManager.translate(0.0, 0.25 + bob, 0.0);
				GlStateManager.scale(0.5, 0.5, 0.5);
			}

			mc.getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.FIXED);
		} finally {
			RenderHelper.disableStandardItemLighting();
			GlStateManager.popMatrix();
		}
	}
}
