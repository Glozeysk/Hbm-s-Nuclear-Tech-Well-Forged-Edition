package com.hbm.handler;

import java.util.HashSet;
import java.util.Set;

import com.hbm.main.MainRegistry;
import com.hbm.render.model.IFirstPersonArmProvider;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Replaces the bare first-person arm with the arm from the equipped chestplate.
 * The vanilla per-hand transform is reproduced so swing and equip animations
 * still match the normal hand.
 */
@SideOnly(Side.CLIENT)
public class ArmorFirstPersonHandler {

	private static final Set<String> LOGGED = new HashSet<>();

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderSpecificHand(RenderSpecificHandEvent event) {
		// Vanilla only shows the main-hand arm. Rendering the empty offhand too
		// would add a third arm during animations that draw their own hands.
		if(event.getHand() != EnumHand.MAIN_HAND || !event.getItemStack().isEmpty()) {
			return;
		}

		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.player;
		if(player == null) {
			return;
		}

		ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
		if(chest.isEmpty() || !(chest.getItem() instanceof ItemArmor)) {
			return;
		}

		ItemArmor armor = (ItemArmor) chest.getItem();
		ModelBiped model = armor.getArmorModel(player, chest, EntityEquipmentSlot.CHEST, null);
		String texture = armor.getArmorTexture(chest, player, EntityEquipmentSlot.CHEST, null);

		if(model == null || texture == null || texture.isEmpty()) {
			logOnce("fail|" + chest.getItem().getRegistryName() + "|" + (model == null ? "nomodel" : "notex"),
					"[ArmorFP] skipped chest=" + chest.getItem().getRegistryName()
							+ " model=" + (model == null ? "null" : model.getClass().getName())
							+ " texture=" + texture);
			return;
		}

		ResourceLocation armTexture = new ResourceLocation(texture);
		if(model instanceof IFirstPersonArmProvider) {
			ResourceLocation specific = ((IFirstPersonArmProvider) model).getFirstPersonArmTexture();
			if(specific != null) {
				armTexture = specific;
			}
		}

		logOnce("ok|" + chest.getItem().getRegistryName() + "|" + model.getClass().getName(),
				"[ArmorFP] chest=" + chest.getItem().getRegistryName()
						+ " model=" + model.getClass().getName()
						+ " baseTexture=" + texture
						+ " armTexture=" + armTexture
						+ " provider=" + (model instanceof IFirstPersonArmProvider));

		EnumHandSide side = event.getHand() == EnumHand.MAIN_HAND
				? player.getPrimaryHand()
				: player.getPrimaryHand().opposite();

		event.setCanceled(true);
		renderArm(player, model, armTexture, side,
				event.getEquipProgress(), event.getSwingProgress());
	}

	private static void logOnce(String key, String message) {
		if(MainRegistry.logger != null && LOGGED.add(key)) {
			MainRegistry.logger.info(message);
		}
	}

	private void renderArm(EntityPlayer player, ModelBiped model, ResourceLocation texture,
			EnumHandSide side, float equipProgress, float swingProgress) {
		boolean right = side != EnumHandSide.LEFT;
		float f = right ? 1.0F : -1.0F;
		float f1 = MathHelper.sqrt(swingProgress);
		float f2 = -0.3F * MathHelper.sin(f1 * (float) Math.PI);
		float f3 = 0.4F * MathHelper.sin(f1 * ((float) Math.PI * 2.0F));
		float f4 = -0.4F * MathHelper.sin(swingProgress * (float) Math.PI);

		GlStateManager.pushMatrix();
		GlStateManager.pushAttrib();
		try {
			GlStateManager.translate(f * (f2 + 0.64000005F), f3 - 0.6F + equipProgress * -0.6F,
					f4 - 0.71999997F);
			GlStateManager.rotate(f * 45.0F, 0.0F, 1.0F, 0.0F);

			float f5 = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
			float f6 = MathHelper.sin(f1 * (float) Math.PI);
			GlStateManager.rotate(f * f6 * 70.0F, 0.0F, 1.0F, 0.0F);
			GlStateManager.rotate(f * f5 * -20.0F, 0.0F, 0.0F, 1.0F);

			GlStateManager.translate(f * -1.0F, 3.6F, 3.5F);
			GlStateManager.rotate(f * 120.0F, 0.0F, 0.0F, 1.0F);
			GlStateManager.rotate(200.0F, 1.0F, 0.0F, 0.0F);
			GlStateManager.rotate(f * -135.0F, 0.0F, 1.0F, 0.0F);
			GlStateManager.translate(f * 5.6F, 0.0F, 0.0F);

			GlStateManager.disableCull();
			GlStateManager.enableBlend();
			GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
					GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
					GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

			Minecraft.getMinecraft().getTextureManager().bindTexture(texture);

			model.isSneak = false;
			model.swingProgress = 0.0F;
			model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, player);

			if(model instanceof IFirstPersonArmProvider) {
				((IFirstPersonArmProvider) model).renderFirstPersonArm(side, 0.0625F);
			} else if(right) {
				model.bipedRightArm.rotateAngleX = 0.0F;
				model.bipedRightArm.rotateAngleY = 0.0F;
				model.bipedRightArm.rotateAngleZ = 0.0F;
				model.bipedRightArm.render(0.0625F);
			} else {
				model.bipedLeftArm.rotateAngleX = 0.0F;
				model.bipedLeftArm.rotateAngleY = 0.0F;
				model.bipedLeftArm.rotateAngleZ = 0.0F;
				model.bipedLeftArm.render(0.0625F);
			}
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.disableBlend();
			GlStateManager.enableCull();
			GlStateManager.popAttrib();
			GlStateManager.popMatrix();
		}
	}
}
