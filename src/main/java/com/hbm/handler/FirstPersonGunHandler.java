package com.hbm.handler;

import org.lwjgl.opengl.GL11;

import com.hbm.items.ModItems;
import com.hbm.main.ResourceManager;
import com.hbm.render.anim.HbmAnimations;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.GlStateManager.DestFactor;
import net.minecraft.client.renderer.GlStateManager.SourceFactor;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import com.hbm.render.model.IFirstPersonArmProvider;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Custom first-person weapon rig for the Sauer shotgun: two visible player hands gripping
 * the weapon and a TaCZ-style lowered sprint pose with a light zoom/aim pose.
 */
@SideOnly(Side.CLIENT)
public class FirstPersonGunHandler {

	private static float sprintBlend = 0.0F;
	private static float aimBlend = 0.0F;
	private static long lastFrameNanos = 0L;

	private static final float GUN_SCALE = 0.24F;
	private static final float AIM_SCALE = 0.32F;
	private static ModelPlayer classicModel;
	private static ModelPlayer slimModel;

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderSpecificHand(RenderSpecificHandEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.player;
		if(player == null || event.getPartialTicks() < 0) return;

		ItemStack main = player.getHeldItem(EnumHand.MAIN_HAND);
		ItemStack off = player.getHeldItem(EnumHand.OFF_HAND);

		if(main.getItem() == ModItems.gun_sauer) {
			if(event.getHand() == EnumHand.MAIN_HAND) {
				event.setCanceled(true);
				renderSauerFirstPerson(player, event, main);
			} else if(off.isEmpty()) {
				event.setCanceled(true); // both arms are rendered as part of the weapon rig
			}
		}
	}

	private static void renderSauerFirstPerson(EntityPlayer player, RenderSpecificHandEvent event, ItemStack stack) {
		float partialTicks = event.getPartialTicks();
		boolean aiming = HbmKeybinds.isGunAiming(player);
		float targetSprint = player.isSprinting() && !aiming ? 1.0F : 0.0F;
		float targetAim = aiming ? 1.0F : 0.0F;

		long now = System.nanoTime();
		float dt = lastFrameNanos == 0L ? 0.016F : MathHelper.clamp((now - lastFrameNanos) / 1.0E9F, 0.0F, 0.1F);
		lastFrameNanos = now;

		float smooth = 1.0F - (float) Math.exp(-dt * 12.0F);
		sprintBlend += (targetSprint - sprintBlend) * smooth;
		aimBlend += (targetAim - aimBlend) * smooth;

		float walk = player.distanceWalkedModified + (player.distanceWalkedModified - player.prevDistanceWalkedModified) * partialTicks;
		float time = player.ticksExisted + partialTicks;

		// Idle / aim / sprint pose in camera space (1 unit = 1 block).
		float idleX = 0.42F, idleY = -0.40F, idleZ = -0.45F;
		float idleYaw = -11.0F, idlePitch = 1.0F, idleRoll = -5.0F;

		// Align the top sight line with the screen center while aiming (crosshair is hidden for guns with sights).
		float aimX = 0.0F, aimY = -1.06F * AIM_SCALE, aimZ = -0.82F;
		float aimYaw = 0.0F, aimPitch = 0.0F, aimRoll = 0.0F;

		// Centered, lowered carry pose while sprinting; pulled closer to the player's body.
		float sprintX = 0.20F, sprintY = -0.34F, sprintZ = -0.50F;
		float sprintYaw = 18.0F, sprintPitch = -10.0F, sprintRoll = -20.0F;

		float px = lerp(idleX, aimX, aimBlend);
		float py = lerp(idleY, aimY, aimBlend);
		float pz = lerp(idleZ, aimZ, aimBlend);
		float yaw = lerp(idleYaw, aimYaw, aimBlend);
		float pitch = lerp(idlePitch, aimPitch, aimBlend);
		float roll = lerp(idleRoll, aimRoll, aimBlend);

		px = lerp(px, sprintX, sprintBlend);
		py = lerp(py, sprintY, sprintBlend);
		pz = lerp(pz, sprintZ, sprintBlend);
		yaw = lerp(yaw, sprintYaw, sprintBlend);
		pitch = lerp(pitch, sprintPitch, sprintBlend);
		roll = lerp(roll, sprintRoll, sprintBlend);

		// TaCZ-like sprint bob and idle breathing sway.
		float bobX = MathHelper.sin(walk * 0.65F) * 0.014F * sprintBlend + MathHelper.sin(time * 0.055F) * 0.002F;
		float bobY = -(Math.abs(MathHelper.cos(walk * 0.65F)) - 0.5F) * 0.016F * sprintBlend + MathHelper.cos(time * 0.045F) * 0.002F;
		float bobRoll = MathHelper.sin(walk * 0.65F) * 1.6F * sprintBlend;

		px += bobX;
		py += bobY;
		roll += bobRoll;

		float gunScale = lerp(GUN_SCALE, AIM_SCALE, aimBlend);

		EnumHand hand = EnumHand.MAIN_HAND;
		double[] recoil = HbmAnimations.getRelevantTransformation("SAUER_RECOIL", hand);
		double[] tilt = HbmAnimations.getRelevantTransformation("SAUER_TILT", hand);
		double[] cock = HbmAnimations.getRelevantTransformation("SAUER_COCK", hand);
		double[] eject = HbmAnimations.getRelevantTransformation("SAUER_SHELL_EJECT", hand);

		GlStateManager.pushMatrix();
		GlStateManager.pushAttrib();
		try {
			GlStateManager.disableCull();
			GlStateManager.enableRescaleNormal();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableLighting();

			// --- Gun ---
			GlStateManager.pushMatrix();
			try {
				GlStateManager.translate(px, py, pz);
				GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
				GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
				GlStateManager.rotate(roll, 0.0F, 0.0F, 1.0F);
				GlStateManager.scale(gunScale, gunScale, gunScale);

				GL11.glTranslated(0, 0, recoil[0] * 2.5D);
				// Keep the gun mostly steady: only a subtle body roll/kick instead of the old 45-degree tilt.
				double pumpRoll = MathHelper.clamp(tilt[0] / 45.0D, 0.0D, 1.0D);
				double pumpKick = MathHelper.clamp(tilt[2] / 30.0D, 0.0D, 1.0D);
				GL11.glRotated(pumpKick * -1.5D, 1, 0, 0);
				GL11.glRotated(pumpRoll * 4.0D, 0, 0, 1);

				Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.sauergun_tex);
				GlStateManager.shadeModel(GL11.GL_SMOOTH);

				// Bolt/pump cycling: starts 500 ms after the shot (500-600 ms pull back, 600-700 ms return).
				double pumpOffset = cock[0] * 1.6D;
				GL11.glTranslated(0, 0, pumpOffset);
				ResourceManager.sauergun.renderPart("Lever");
				GL11.glTranslated(0, 0, -pumpOffset);

				if(eject[2] > 0.001D) {
					GL11.glTranslated(eject[2] * 10, -eject[2], 0);
					GL11.glRotated(eject[2] * 90, -1, 0, 0);
					ResourceManager.sauergun.renderPart("Shell");
					GL11.glRotated(eject[2] * 90, 1, 0, 0);
					GL11.glTranslated(-eject[2] * 10, eject[2], 0);
				} else {
					ResourceManager.sauergun.renderPart("Shell");
				}

				ResourceManager.sauergun.renderPart("Gun");
				GlStateManager.shadeModel(GL11.GL_FLAT);
			} finally {
				GlStateManager.popMatrix();
			}

			// --- Muzzle flash ---
			if(recoil[0] > 0.02D) {
				drawMuzzleFlash(player, px, py, pz, yaw, pitch, roll, gunScale, (float) recoil[0]);
			}

			// --- Hands / arms (in gun rig space so they follow sprint/aim/recoil) ---
			GlStateManager.pushMatrix();
			try {
				GlStateManager.translate(px, py, pz);
				GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
				GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
				GlStateManager.rotate(roll, 0.0F, 0.0F, 1.0F);
				GlStateManager.scale(gunScale, gunScale, gunScale);
				GL11.glTranslated(0, 0, recoil[0] * 2.5D);
				// Undo the outer gun scale so limbs can be authored in block-space units.
				GlStateManager.scale(1.0F / gunScale, 1.0F / gunScale, 1.0F / gunScale);

				// Hand anchors in gun model space, converted to block-space relative to the rig.
				// Right hand on the pistol grip/stock wrist, left hand under the fore-end.
				float rightX = 0.02F * gunScale, rightY = -0.28F * gunScale, rightZ = 0.02F * gunScale;
				float leftX = -0.02F * gunScale, leftY = 0.36F * gunScale, leftZ = (-3.05F + (float) (cock[0] * 1.6D)) * gunScale;

				GlStateManager.enableTexture2D();
				GlStateManager.enableLighting();
				GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

				ArmVisuals visuals = getArmVisuals(player);
				renderArm(visuals, false, rightX, rightY, rightZ, 0.32F, -0.42F, 0.38F);
				renderArm(visuals, true, leftX, leftY, leftZ, -0.45F, -0.48F, 0.42F);
			} finally {
				GlStateManager.popMatrix();
			}
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableCull();
			GlStateManager.disableRescaleNormal();
			GlStateManager.popAttrib();
			GlStateManager.popMatrix();
		}
	}

	private static void drawMuzzleFlash(EntityPlayer player, float px, float py, float pz,
			float yaw, float pitch, float roll, float gunScale, float recoil) {
		float lx = 0.0F;
		float ly = 0.72F;
		float lz = -5.05F;
		float x = lx * gunScale, y = ly * gunScale, z = lz * gunScale;

		double rr = Math.toRadians(roll);
		double rp = Math.toRadians(pitch);
		double ry = Math.toRadians(yaw);
		double x1 = x * Math.cos(rr) - y * Math.sin(rr);
		double y1 = x * Math.sin(rr) + y * Math.cos(rr);
		double z1 = z;
		double x2 = x1;
		double y2 = y1 * Math.cos(rp) - z1 * Math.sin(rp);
		double z2 = y1 * Math.sin(rp) + z1 * Math.cos(rp);
		double x3 = x2 * Math.cos(ry) + z2 * Math.sin(ry);
		double z3 = -x2 * Math.sin(ry) + z2 * Math.cos(ry);

		float mx = px + (float) x3;
		float my = py + (float) y2;
		float mz = pz + (float) z3;
		float size = 0.12F + 0.10F * MathHelper.clamp(recoil / 0.5F, 0.0F, 1.0F);
		float flicker = 0.85F + 0.15F * MathHelper.sin((player.ticksExisted + player.world.rand.nextFloat()) * 6.0F);
		size *= flicker;

		float u1 = 32.0F / 512.0F;
		float u2 = 228.0F / 512.0F;
		float v1 = 20.0F / 512.0F;
		float v2 = 220.0F / 512.0F;

		GlStateManager.pushAttrib();
		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(mx, my, mz);
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE);
			GlStateManager.disableLighting();
			GlStateManager.depthMask(false);
			GlStateManager.disableCull();
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.mflash);
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

			Tessellator tess = Tessellator.getInstance();
			BufferBuilder buf = tess.getBuffer();
			buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
			buf.pos(-size, -size, 0.0D).tex(u1, v2).color(255, 255, 255, 255).endVertex();
			buf.pos(size, -size, 0.0D).tex(u2, v2).color(255, 255, 255, 255).endVertex();
			buf.pos(size, size, 0.0D).tex(u2, v1).color(255, 255, 255, 255).endVertex();
			buf.pos(-size, size, 0.0D).tex(u1, v1).color(255, 255, 255, 255).endVertex();
			tess.draw();
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableLighting();
			GlStateManager.depthMask(true);
			GlStateManager.enableCull();
			GlStateManager.disableBlend();
			GlStateManager.popMatrix();
			GlStateManager.popAttrib();
		}
	}

	private static ModelPlayer getPlayerModel(EntityPlayer player) {
		String skinType = player instanceof AbstractClientPlayer ? ((AbstractClientPlayer) player).getSkinType() : "default";
		boolean slim = "slim".equals(skinType);
		ModelPlayer model = slim ? slimModel : classicModel;
		if(model == null) {
			model = new ModelPlayer(0.0F, slim);
			model.bipedRightArm.rotationPointX = 0.0F;
			model.bipedRightArm.rotationPointY = 0.0F;
			model.bipedRightArm.rotationPointZ = 0.0F;
			model.bipedLeftArm.rotationPointX = 0.0F;
			model.bipedLeftArm.rotationPointY = 0.0F;
			model.bipedLeftArm.rotationPointZ = 0.0F;
			if(slim) slimModel = model; else classicModel = model;
		}
		return model;
	}

	private static final class ArmVisuals {
		ModelBiped model;
		ResourceLocation texture;
		boolean armor;
	}

	private static ArmVisuals getArmVisuals(EntityPlayer player) {
		ArmVisuals visuals = new ArmVisuals();
		ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
		if(!chest.isEmpty() && chest.getItem() instanceof ItemArmor) {
			ItemArmor armor = (ItemArmor) chest.getItem();
			ModelBiped armorModel = armor.getArmorModel(player, chest, EntityEquipmentSlot.CHEST, null);
			String armorTexture = armor.getArmorTexture(chest, player, EntityEquipmentSlot.CHEST, null);
			if(armorModel != null && armorTexture != null && !armorTexture.isEmpty()) {
				ResourceLocation loc = new ResourceLocation(armorTexture);
				if(armorModel instanceof IFirstPersonArmProvider) {
					ResourceLocation specific = ((IFirstPersonArmProvider) armorModel).getFirstPersonArmTexture();
					if(specific != null) loc = specific;
				}
				visuals.model = armorModel;
				visuals.texture = loc;
				visuals.armor = true;
				return visuals;
			}
		}
		visuals.model = getPlayerModel(player);
		visuals.texture = ((AbstractClientPlayer) player).getLocationSkin();
		visuals.armor = false;
		return visuals;
	}

	/**
	 * Renders one player arm from a shoulder point toward the given grip anchor.
	 * @param shoulderOffset offset from the hand anchor to the shoulder in gun-local block space
	 */
	private static void renderArm(ArmVisuals visuals, boolean leftArm,
			float handX, float handY, float handZ, float shoulderOffsetX, float shoulderOffsetY, float shoulderOffsetZ) {
		float dx = -shoulderOffsetX;
		float dy = -shoulderOffsetY;
		float dz = -shoulderOffsetZ;
		float len = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
		if(len < 1.0E-4F) return;
		dx /= len; dy /= len; dz /= len;

		// ModelRenderer hand end is at y = 10 px * 0.0625 = 0.625 blocks from the arm pivot.
		float armLength = 0.625F;
		float px = handX - dx * armLength;
		float py = handY - dy * armLength;
		float pz = handZ - dz * armLength;

		float theta = (float) Math.toDegrees(-Math.asin(MathHelper.clamp(dx, -1.0F, 1.0F)));
		float cosTheta = MathHelper.sqrt(Math.max(0.0F, 1.0F - dx * dx));
		float phi = (float) Math.toDegrees(Math.atan2(dz, dy));

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(px, py, pz);
			GlStateManager.rotate(phi, 1.0F, 0.0F, 0.0F);
			GlStateManager.rotate(theta, 0.0F, 0.0F, 1.0F);
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			Minecraft.getMinecraft().getTextureManager().bindTexture(visuals.texture);
			if(visuals.armor && visuals.model instanceof IFirstPersonArmProvider) {
				// Normalize OBJ armor arms (authored in full body model coordinates) to the shoulder origin.
				float side = leftArm ? 1.0F : -1.0F;
				GlStateManager.translate(side * -6.5F * 0.0625F, -2.0F * 0.0625F, 0.0F);
				((IFirstPersonArmProvider) visuals.model).renderFirstPersonArm(leftArm ? EnumHandSide.LEFT : EnumHandSide.RIGHT, 0.0625F);
			} else {
				ModelBiped model = visuals.model;
				ModelRenderer arm = leftArm ? model.bipedLeftArm : model.bipedRightArm;
				float ox = arm.rotationPointX, oy = arm.rotationPointY, oz = arm.rotationPointZ;
				float rx = arm.rotateAngleX, ry = arm.rotateAngleY, rz = arm.rotateAngleZ;
				arm.rotationPointX = 0.0F;
				arm.rotationPointY = 0.0F;
				arm.rotationPointZ = 0.0F;
				arm.rotateAngleX = 0.0F;
				arm.rotateAngleY = 0.0F;
				arm.rotateAngleZ = 0.0F;
				arm.render(0.0625F);
				arm.rotationPointX = ox; arm.rotationPointY = oy; arm.rotationPointZ = oz;
				arm.rotateAngleX = rx; arm.rotateAngleY = ry; arm.rotateAngleZ = rz;
			}
		} finally {
			GlStateManager.popMatrix();
		}
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}
}
