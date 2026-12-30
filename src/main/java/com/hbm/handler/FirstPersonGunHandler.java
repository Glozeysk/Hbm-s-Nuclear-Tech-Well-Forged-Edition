package com.hbm.handler;

import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Vector4f;

import com.hbm.animloader.AnimationWrapper;
import com.hbm.animloader.AnimationWrapper.EndResult;
import com.hbm.animloader.AnimationWrapper.EndType;
import com.hbm.interfaces.IHoldableWeapon;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.ItemGunBase;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.main.ResourceManager;
import com.hbm.render.GLCompat;
import com.hbm.render.RenderHelper;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.ItemRenderJShotgun;
import com.hbm.render.item.weapon.ItemRenderWeaponObj;
import com.hbm.render.item.weapon.ItemRenderWeaponSchrabidiumRevolver;
import com.hbm.util.BobMathUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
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
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import com.hbm.render.model.IFirstPersonArmProvider;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Custom first-person weapon rig for the Sauer, KS-23 and Occult shotguns: two visible player hands gripping
 * the weapon and a TaCZ-style lowered sprint pose with a light zoom/aim pose.
 */
@SideOnly(Side.CLIENT)
public class FirstPersonGunHandler {

	private static float sprintBlend = 0.0F;
	private static float aimBlend = 0.0F;
	private static float reloadBlend = 0.0F;
	private static float jsReloadBlend = 0.0F;
	private static long lastFrameNanos = 0L;
	private static long reloadLoopStartNanos = 0L;
	private static boolean wasReloading = false;

	private static final float GUN_SCALE = 0.24F;
	private static final float AIM_SCALE = 0.32F;
	private static final float KS23_SCALE = 0.72F;
	private static final float KS23_AIM_SCALE = 0.95F;
	private static final float JSHOTGUN_SCALE = 0.96F;
	private static final float JSHOTGUN_AIM_SCALE = 1.28F;
	private static final float GPS_SCALE = 0.64F;
	private static final float GPS_IDLE_X = 0.055F;
	private static final float GPS_IDLE_Y = -0.15F;
	private static final float GPS_IDLE_Z = -0.58F;
	private static final float GPS_PITCH = -21.0F;
	private static final long GPS_BUTTON_PRESS_DURATION_NANOS = 420_000_000L;
	private static long gpsButtonPressStartNanos = 0L;
	// Model-local grip point for the Occult shotgun, used to normalize its animated model to the rig origin.
	private static final float JSHOTGUN_GRIP_X = -0.47F;
	private static final float JSHOTGUN_GRIP_Y = 1.49F;
	private static final float JSHOTGUN_GRIP_Z = 0.69F;
	// The exported model has baked-in skew between its grip and barrel; straighten it in the rig.
	private static final float JSHOTGUN_STRAIGHTEN_YAW = 6.62F;
	private static final float JSHOTGUN_STRAIGHTEN_PITCH = -5.25F;
	private static final double[] ZERO = new double[]{0, 0, 0};
	private static ModelPlayer classicModel;
	private static ModelPlayer slimModel;

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderHand(RenderHandEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.player;
		if(player == null || !player.isSneaking() || !mc.gameSettings.viewBobbing) return;

		ItemStack main = player.getHeldItem(EnumHand.MAIN_HAND);
		ItemStack off = player.getHeldItem(EnumHand.OFF_HAND);
		boolean customRig = main.getItem() instanceof IHoldableWeapon || off.getItem() instanceof IHoldableWeapon
				|| main.getItem() == ModItems.oil_detector || off.getItem() == ModItems.oil_detector;
		if(!customRig) return;

		// While crouched, vanilla view bobbing makes the held rig and hands bob vertically.
		// Keep normal standing/walking bobbing untouched and only stabilize the sneak pose.
		cancelViewBobbing(player, event.getPartialTicks());
	}

	private static void cancelViewBobbing(EntityPlayer player, float partialTicks) {
		float f = player.distanceWalkedModified - player.prevDistanceWalkedModified;
		float f1 = -(player.distanceWalkedModified + f * partialTicks);
		float f2 = player.prevCameraYaw + (player.cameraYaw - player.prevCameraYaw) * partialTicks;
		float f3 = player.prevCameraPitch + (player.cameraPitch - player.prevCameraPitch) * partialTicks;

		float tx = MathHelper.sin(f1 * (float) Math.PI) * f2 * 0.5F;
		float ty = -Math.abs(MathHelper.cos(f1 * (float) Math.PI) * f2);
		float roll = MathHelper.sin(f1 * (float) Math.PI) * f2 * 3.0F;
		float pitch = Math.abs(MathHelper.cos(f1 * (float) Math.PI - 0.2F) * f2) * 5.0F;

		// Inverse of EntityRenderer.applyBobbing.
		GlStateManager.rotate(-f3, 1.0F, 0.0F, 0.0F);
		GlStateManager.rotate(-pitch, 1.0F, 0.0F, 0.0F);
		GlStateManager.rotate(-roll, 0.0F, 0.0F, 1.0F);
		GlStateManager.translate(-tx, -ty, 0.0D);
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderSpecificHand(RenderSpecificHandEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.player;
		if(player == null || event.getPartialTicks() < 0) return;

		ItemStack main = player.getHeldItem(EnumHand.MAIN_HAND);
		ItemStack off = player.getHeldItem(EnumHand.OFF_HAND);

		boolean ks23 = main.getItem() == ModItems.gun_ks23;
		boolean jshotgun = main.getItem() == ModItems.jshotgun;
		boolean flamer = main.getItem() == ModItems.gun_flamer;
		boolean schrabRevolver = main.getItem() == ModItems.gun_revolver_schrabidium;
		boolean gps = main.getItem() == ModItems.oil_detector;
		if(main.getItem() == ModItems.gun_sauer || ks23 || jshotgun || flamer || schrabRevolver || gps) {
			if(event.getHand() == EnumHand.MAIN_HAND) {
				event.setCanceled(true);
				if(flamer) {
					renderFlamer(player, event, main);
				} else if(schrabRevolver) {
					renderSchrabidiumRevolver(player, event, main);
				} else if(gps) {
					renderGps(player, event);
				} else {
					renderFirstPerson(player, event, main, ks23, jshotgun);
				}
			} else if(schrabRevolver || gps || off.isEmpty()) {
				event.setCanceled(true); // both arms are rendered as part of the custom two-handed rig
			}
		}
	}

	private static void renderFirstPerson(EntityPlayer player, RenderSpecificHandEvent event, ItemStack stack, boolean ks23, boolean jshotgun) {
		float partialTicks = event.getPartialTicks();
		boolean aiming = HbmKeybinds.isGunAiming(player);
		AnimationWrapper jsReload = jshotgun ? HbmAnimations.getRelevantBlenderAnim(EnumHand.MAIN_HAND) : null;
		boolean jsReloadActive = false;
		if(jsReload != null && jsReload != AnimationWrapper.EMPTY) {
			int diff = (int) (System.currentTimeMillis() - jsReload.startTime);
			diff *= jsReload.speedScale;
			jsReloadActive = diff <= jsReload.anim.length;
		}
		boolean reloading = ks23 && ItemGunBase.getIsReloading(stack);
		float targetSprint = player.isSprinting() && !aiming && !reloading ? 1.0F : 0.0F;
		float targetAim = aiming && !reloading ? 1.0F : 0.0F;
		float targetReload = reloading ? 1.0F : 0.0F;

		long now = System.nanoTime();
		float dt = lastFrameNanos == 0L ? 0.016F : MathHelper.clamp((now - lastFrameNanos) / 1.0E9F, 0.0F, 0.1F);
		lastFrameNanos = now;

		float smooth = 1.0F - (float) Math.exp(-dt * 12.0F);
		sprintBlend += (targetSprint - sprintBlend) * smooth;
		aimBlend += (targetAim - aimBlend) * smooth;
		reloadBlend += (targetReload - reloadBlend) * smooth;

		float targetJsReload = jsReloadActive ? 1.0F : 0.0F;
		float jsStep = dt * 7.0F;
		if(jsReloadBlend < targetJsReload) {
			jsReloadBlend = Math.min(targetJsReload, jsReloadBlend + jsStep);
		} else if(jsReloadBlend > targetJsReload) {
			jsReloadBlend = Math.max(targetJsReload, jsReloadBlend - jsStep);
		}
		float jsReloadArmAlpha = jsReloadBlend * jsReloadBlend * (3.0F - 2.0F * jsReloadBlend);

		float baseScale = ks23 ? KS23_SCALE : jshotgun ? JSHOTGUN_SCALE : GUN_SCALE;
		float aimScale = ks23 ? KS23_AIM_SCALE : jshotgun ? JSHOTGUN_AIM_SCALE : AIM_SCALE;

		float walk = player.distanceWalkedModified + (player.distanceWalkedModified - player.prevDistanceWalkedModified) * partialTicks;
		float time = player.ticksExisted + partialTicks;

		// Idle / aim / sprint pose in camera space (1 unit = 1 block).
		float idleX = ks23 ? 0.36F : 0.42F;
		float idleY = ks23 ? -0.22F : jshotgun ? -0.44F : -0.40F;
		float idleZ = ks23 ? -0.55F : jshotgun ? -0.58F : -0.45F;
		float idleYaw = ks23 ? -8.0F : jshotgun ? -10.0F : -11.0F, idlePitch = ks23 ? 2.0F : 1.0F, idleRoll = ks23 ? -4.0F : -5.0F;

		// Align the top sight line with the screen center while aiming (crosshair is hidden for guns with sights).
		float topY = ks23 ? 0.19F : jshotgun ? 0.33F : 1.06F;
		float aimX = 0.0F, aimY = -topY * aimScale - (jshotgun ? 0.06F : 0.0F), aimZ = jshotgun ? -0.80F : -0.82F;
		float aimYaw = 0.0F, aimPitch = 0.0F, aimRoll = 0.0F;

		// Centered, lowered carry pose while sprinting; pulled closer to the player's body.
		float sprintX = ks23 ? 0.18F : jshotgun ? 0.18F : 0.20F;
		float sprintY = ks23 ? -0.24F : jshotgun ? -0.56F : -0.34F;
		float sprintZ = ks23 ? -0.54F : jshotgun ? -0.55F : -0.50F;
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
		if(player.isSneaking()) bobY = 0.0F;

		px += bobX;
		py += bobY;
		roll += bobRoll;

		// KS-23 reloading (TaCZ-style): tilt the gun to the left, pull shells from below the screen
		// into the loading port one by one, and let the hand return to the fore-end when the reload ends.
		if(ks23 && reloadBlend > 0.001F) {
			px += reloadBlend * 0.03F;
			py += reloadBlend * 0.02F;
			pz += reloadBlend * 0.03F;
			yaw += reloadBlend * 4.0F;
			pitch += reloadBlend * 6.0F;
			roll += reloadBlend * -42.0F;
		}

		EnumHand hand = EnumHand.MAIN_HAND;
		String recoilBus = ks23 ? "KS23_RECOIL" : jshotgun ? "JS_RECOIL" : "SAUER_RECOIL";
		double[] recoil = HbmAnimations.getRelevantTransformation(recoilBus, hand);
		if(jshotgun) {
			// The Occult shotgun model is rendered in rig space; kick the whole rig back on recoil.
			pz += (float) recoil[0] * 0.45F;
		}
		double[] tilt = ks23 || jshotgun ? ZERO : HbmAnimations.getRelevantTransformation("SAUER_TILT", hand);
		double[] cock = ks23 || jshotgun ? ZERO : HbmAnimations.getRelevantTransformation("SAUER_COCK", hand);
		double[] eject = ks23 || jshotgun ? ZERO : HbmAnimations.getRelevantTransformation("SAUER_SHELL_EJECT", hand);
		double recoilMultiplier = ks23 ? 0.5D : 2.5D;
		double recoilOffset = jshotgun ? 0.0D : recoil[0] * recoilMultiplier;

		float gunScale = lerp(baseScale, aimScale, aimBlend);

		// Hand anchor positions in normalized gun model coordinates.
		float rightModelX, rightModelY, rightModelZ, leftModelX, leftModelY, leftModelZ;
		float shellX = 0.0F, shellY = 0.0F, shellZ = 0.0F;
		boolean drawShell = false;
		if(ks23) {
			// Hands sit lower under the gun so the shotgun rests on them instead of clipping through the arms.
			rightModelX = 0.0F; rightModelY = -0.16F; rightModelZ = 0.02F;
			float reloadPhase = 0.0F;
			if(reloading) {
				if(!wasReloading) {
					// Short intro pause while the hand drops to the shell source.
					reloadLoopStartNanos = now + 150_000_000L;
				}
				int durationTicks = Math.max(1, ((ItemGunBase) stack.getItem()).mainConfig.reloadDuration);
				float shellSeconds = Math.max(0.25F, (durationTicks + 1) / 20.0F);
				long elapsedNanos = now - reloadLoopStartNanos;
				if(elapsedNanos > 0L) {
					float elapsedSeconds = elapsedNanos / 1.0E9F;
					reloadPhase = (elapsedSeconds / shellSeconds) % 1.0F;
				}
			}
			wasReloading = reloading;
			float[] anchor = sampleReloadPath(reloadPhase);
			// Blend between the normal fore-end grip and the reload loop (smooth intro/outro).
			leftModelX = lerp(0.0F, anchor[0], reloadBlend);
			leftModelY = lerp(-0.03F, anchor[1], reloadBlend);
			leftModelZ = lerp(-0.72F, anchor[2], reloadBlend);
			// The shell is carried smoothly in the left hand; it vanishes while pushed inside the receiver,
			// occluded by the hand and the gun body.
			if(reloadPhase >= 0.05F && reloadPhase < 0.52F && reloadBlend > 0.3F) {
				drawShell = true;
				shellX = leftModelX;
				shellY = leftModelY + 0.03F;
				shellZ = leftModelZ - 0.02F;
			}
		} else if(jshotgun) {
			// Hand anchors in straightened Occult shotgun model space:
			// right hand on the grip, left hand under the pump/fore-end; further left while aiming to clear the receiver.
			rightModelX = 0.0F; rightModelY = -0.02F; rightModelZ = 0.02F;
			leftModelX = lerp(-0.14F, -0.22F, aimBlend);
			leftModelY = -0.06F; leftModelZ = -0.77F;
		} else {
			rightModelX = 0.02F; rightModelY = -0.28F; rightModelZ = 0.02F;
			leftModelX = -0.02F; leftModelY = 0.36F; leftModelZ = -3.05F + (float) (cock[0] * 1.6D);
		}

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

				if(ks23) {
					// Normalize KS23 model: rotate muzzle forward and put the grip at the rig origin.
					GL11.glRotated(180, 0, 1, 0);
					GL11.glTranslated(0, 0.14D, 0.95D);
					GL11.glTranslated(0, 0, recoilOffset);
					Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.ks23_tex);
					GlStateManager.shadeModel(GL11.GL_SMOOTH);
					ResourceManager.ks23.renderAll();
					GlStateManager.shadeModel(GL11.GL_FLAT);
				} else if(jshotgun) {
					// Normalize animated Occult shotgun model: muzzle forward (-Z), grip at the rig origin.
					// The straighten rotations cancel yaw/pitch skew baked into the exported model.
					GL11.glRotated(JSHOTGUN_STRAIGHTEN_PITCH, 1, 0, 0);
					GL11.glRotated(JSHOTGUN_STRAIGHTEN_YAW, 0, 1, 0);
					GL11.glRotated(180, 0, 1, 0);
					GL11.glTranslated(-JSHOTGUN_GRIP_X, -JSHOTGUN_GRIP_Y, -JSHOTGUN_GRIP_Z);
					renderJShotgun(player, stack, jsReload, jsReloadActive, jsReloadArmAlpha);
				} else {
					GL11.glTranslated(0, 0, recoilOffset);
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
				}
			} finally {
				GlStateManager.popMatrix();
			}

			// --- Reload shell (normalised gun model space, same space as the arm anchors) ---
			if(drawShell) {
				GlStateManager.pushMatrix();
				try {
					GlStateManager.translate(px, py, pz);
					GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
					GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
					GlStateManager.rotate(roll, 0.0F, 0.0F, 1.0F);
					GlStateManager.scale(gunScale, gunScale, gunScale);
					GL11.glTranslated(0, 0, recoilOffset);
					drawShotgunShell(shellX, shellY, shellZ);
				} finally {
					GlStateManager.popMatrix();
				}
			}

			// --- Muzzle flash ---
			// The Occult shotgun model contains its own animated Flash1/Flash2 quads, so it does not use the generic flash.
			if(!jshotgun && recoil[0] > 0.02D) {
				float muzzleY = ks23 ? 0.13F : 0.72F;
				float muzzleZ = ks23 ? -1.42F : -5.05F;
				drawMuzzleFlash(player, px, py, pz, yaw, pitch, roll, gunScale, (float) recoil[0], 0.0F, muzzleY, muzzleZ, (float) recoilOffset);
			}

			// --- Hands / arms (in gun rig space so they follow sprint/aim/recoil) ---
			// During the Occult shotgun reload the built-in animated arms (now armor-aware) are rendered by the model.
			// Cross-fade with the regular rig arms at the start/end so the hands transition smoothly instead of popping.
			if(!(jshotgun && jsReloadArmAlpha > 0.999F)) {
				GlStateManager.pushMatrix();
				try {
					GlStateManager.translate(px, py, pz);
					GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
					GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
					GlStateManager.rotate(roll, 0.0F, 0.0F, 1.0F);
					GlStateManager.scale(gunScale, gunScale, gunScale);
					GL11.glTranslated(0, 0, recoilOffset);
					// Undo the outer gun scale so limbs can be authored in block-space units.
					GlStateManager.scale(1.0F / gunScale, 1.0F / gunScale, 1.0F / gunScale);

					// Hand anchors in normalised gun model space, converted to block-space relative to the rig.
					float rightX = rightModelX * gunScale, rightY = rightModelY * gunScale, rightZ = rightModelZ * gunScale;
					float leftX = leftModelX * gunScale, leftY = leftModelY * gunScale, leftZ = leftModelZ * gunScale;
					float armAlpha = jshotgun ? 1.0F - jsReloadArmAlpha : 1.0F;

					GlStateManager.enableTexture2D();
					GlStateManager.enableLighting();
					GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

					ArmVisuals visuals = getArmVisuals(player);
					renderArm(visuals, true, leftX, leftY, leftZ, -0.45F, -0.48F, 0.42F, armAlpha);
					renderArm(visuals, false, rightX, rightY, rightZ, 0.32F, -0.42F, 0.38F, armAlpha);
				} finally {
					GlStateManager.popMatrix();
				}
			}
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableCull();
			GlStateManager.disableRescaleNormal();
			GlStateManager.popAttrib();
			GlStateManager.popMatrix();
		}
	}

	private static void renderSchrabidiumRevolver(EntityPlayer player, RenderSpecificHandEvent event, ItemStack stack) {
		long now = System.nanoTime();
		float dt = lastFrameNanos == 0L ? 0.016F : MathHelper.clamp((now - lastFrameNanos) / 1.0E9F, 0.0F, 0.1F);
		lastFrameNanos = now;
		float smooth = 1.0F - (float) Math.exp(-dt * 12.0F);
		boolean aiming = HbmKeybinds.isGunAiming(player);
		boolean reloading = ItemGunBase.getIsReloading(stack);

		float targetAim = aiming && !reloading ? 1.0F : 0.0F;
		float targetSprint = player.isSprinting() && !aiming && !reloading ? 1.0F : 0.0F;
		aimBlend += (targetAim - aimBlend) * smooth;
		sprintBlend += (targetSprint - sprintBlend) * smooth;

		EnumHand hand = EnumHand.MAIN_HAND;
		double[] recoil = HbmAnimations.getRelevantTransformation("REV_RECOIL", hand);
		double[] cylinder = HbmAnimations.getRelevantTransformation("REV_CYLINDER", hand);
		double[] hammer = HbmAnimations.getRelevantTransformation("REV_HAMMER", hand);
		double[] trigger = HbmAnimations.getRelevantTransformation("REV_TRIGGER", hand);

		float walk = player.distanceWalkedModified + (player.distanceWalkedModified - player.prevDistanceWalkedModified) * event.getPartialTicks();
		float time = player.ticksExisted + event.getPartialTicks();

		// Camera-space pose: one right hand holds the revolver; centered for aiming, tucked close to the body while sprinting.
		float idleX = 0.406F, idleY = -0.400F, idleZ = -1.189F;
		float idleYaw = -4.0F, idlePitch = 2.0F, idleRoll = -3.0F;
		float aimX = 0.0F, aimY = -0.310F, aimZ = -1.305F;
		float aimYaw = 0.0F, aimPitch = 0.0F, aimRoll = 0.0F;
		float sprintX = 0.110F, sprintY = -0.380F, sprintZ = -0.920F;
		float sprintYaw = 28.0F, sprintPitch = -28.0F, sprintRoll = -26.0F;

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

		float bobX = MathHelper.sin(walk * 0.65F) * 0.020F * sprintBlend + MathHelper.sin(time * 0.055F) * 0.0026F;
		float bobY = -(Math.abs(MathHelper.cos(walk * 0.65F)) - 0.5F) * 0.023F * sprintBlend + MathHelper.cos(time * 0.045F) * 0.0026F;
		float bobRoll = MathHelper.sin(walk * 0.65F) * 1.6F * sprintBlend;
		if(player.isSneaking()) bobY = 0.0F;
		px += bobX;
		py += bobY;
		roll += bobRoll;

		float recoilKick = (float) recoil[0];
		pz += recoilKick * 0.070F;
		py += recoilKick * 0.013F;
		pitch -= recoilKick * 13.0F;
		roll += recoilKick * 2.0F;

		float gunScale = lerp(1.55F, 1.68F, aimBlend);

		GlStateManager.pushMatrix();
		GlStateManager.pushAttrib();
		try {
			GlStateManager.disableCull();
			GlStateManager.enableRescaleNormal();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableLighting();

			GlStateManager.pushMatrix();
			try {
				GlStateManager.translate(px, py, pz);
				GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
				GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
				GlStateManager.rotate(roll, 0.0F, 0.0F, 1.0F);
				GlStateManager.scale(gunScale, gunScale, gunScale);
				ItemRenderWeaponSchrabidiumRevolver.renderAnimated(cylinder[0], hammer[0], trigger[0]);
			} finally {
				GlStateManager.popMatrix();
			}

			if(recoilKick > 0.02F) {
				// muzzle position in model space (model muzzle points along -Z)
				drawMuzzleFlash(player, px, py, pz, yaw, pitch, roll, gunScale, recoilKick, 0.0F, 0.0758F, -0.520F, 0.0F);
			}

			float[] rightGrip = rigPointToCamera(0.005F, -0.105F, 0.178F, px, py, pz, yaw, pitch, roll, gunScale);
			GlStateManager.enableTexture2D();
			GlStateManager.enableLighting();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			ArmVisuals visuals = getArmVisuals(player);
			// Keep the right shoulder anchored near the camera so the arm extends straight forward toward the grip
			// in idle/aim and folds across the body when the revolver is tucked in during sprinting.
			float shoulderX = 0.44F, shoulderY = -0.44F, shoulderZ = -0.24F;
			renderArm(visuals, false, rightGrip[0], rightGrip[1], rightGrip[2],
					shoulderX - rightGrip[0], shoulderY - rightGrip[1], shoulderZ - rightGrip[2], 1.0F);
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableCull();
			GlStateManager.disableRescaleNormal();
			GlStateManager.popAttrib();
			GlStateManager.popMatrix();
		}
	}

	private static void renderGps(EntityPlayer player, RenderSpecificHandEvent event) {
		float partialTicks = event.getPartialTicks();
		float walk = player.distanceWalkedModified + (player.distanceWalkedModified - player.prevDistanceWalkedModified) * partialTicks;
		float time = player.ticksExisted + partialTicks;

		// Two-handed map-style carry: centered, slightly below the crosshair and tilted up toward the face.
		float px = GPS_IDLE_X;
		float py = GPS_IDLE_Y;
		float pz = GPS_IDLE_Z;
		float yaw = 0.0F;
		float pitch = GPS_PITCH;
		float roll = 0.0F;
		float scale = GPS_SCALE;

		// Subtle idle sway; walking bob is damped so the screen stays readable.
		float bobX = MathHelper.sin(time * 0.045F) * 0.0022F;
		float bobY = MathHelper.cos(time * 0.038F) * 0.0020F;
		float bobRoll = MathHelper.sin(time * 0.030F) * 0.45F;
		float walkSin = MathHelper.sin(walk * 0.65F);
		float walkCos = MathHelper.cos(walk * 0.65F);
		px += bobX + walkSin * 0.0030F;
		if(!player.isSneaking()) py += bobY - Math.abs(walkCos) * 0.0030F;
		roll += bobRoll;

		float buttonProgress = getGpsButtonPressProgress();
		float pressReach = 0.0F;
		float pressDepth = 0.0F;
		if(buttonProgress >= 0.0F) {
			if(buttonProgress < 0.30F) {
				pressReach = smoothStep(buttonProgress / 0.30F);
			} else if(buttonProgress < 0.70F) {
				pressReach = 1.0F;
			} else {
				pressReach = 1.0F - smoothStep((buttonProgress - 0.70F) / 0.30F);
			}
			if(buttonProgress > 0.35F && buttonProgress < 0.65F) {
				if(buttonProgress < 0.50F) {
					pressDepth = smoothStep((buttonProgress - 0.35F) / 0.15F);
				} else if(buttonProgress < 0.55F) {
					pressDepth = 1.0F;
				} else {
					pressDepth = 1.0F - smoothStep((buttonProgress - 0.55F) / 0.10F);
				}
			}
		}

		GlStateManager.pushMatrix();
		GlStateManager.pushAttrib();
		try {
			GlStateManager.disableCull();
			GlStateManager.enableRescaleNormal();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableLighting();

			GlStateManager.pushMatrix();
			try {
				GlStateManager.translate(px, py, pz);
				GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
				GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
				GlStateManager.rotate(roll, 0.0F, 0.0F, 1.0F);
				GlStateManager.scale(scale, scale, scale);
				Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.gps_tex);
				// The detector texture is crisp 64x64 pixel art; keep it from blurring when held close.
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
				GlStateManager.shadeModel(GL11.GL_SMOOTH);
				ResourceManager.gps.renderAll();
				GlStateManager.shadeModel(GL11.GL_FLAT);
				com.hbm.render.GpsScreenRenderer.render(player, partialTicks);
			} finally {
				GlStateManager.popMatrix();
			}

			// Both hands grip the sides of the device; on Shift+Right-click the right hand moves to the lower key.
			float[] leftGrip = rigPointToCamera(-0.35F, -0.31F, 0.03F, px, py, pz, yaw, pitch, roll, scale);
			float rightHandX = lerp(0.29F, -0.03F, pressReach);
			float rightHandY = lerp(-0.27F, -0.206F, pressReach);
			float rightHandZ = lerp(0.04F, 0.112F, pressReach) - pressDepth * 0.030F;
			float[] rightGrip = rigPointToCamera(rightHandX, rightHandY, rightHandZ, px, py, pz, yaw, pitch, roll, scale);
			GlStateManager.enableTexture2D();
			GlStateManager.enableLighting();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			ArmVisuals visuals = getArmVisuals(player);
			renderArm(visuals, true, leftGrip[0], leftGrip[1], leftGrip[2], -0.44F, -0.52F, 0.36F, 1.0F);
			renderArm(visuals, false, rightGrip[0], rightGrip[1], rightGrip[2], 0.44F, -0.52F, 0.36F, 1.0F);
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableCull();
			GlStateManager.disableRescaleNormal();
			GlStateManager.popAttrib();
			GlStateManager.popMatrix();
		}
	}

	public static void triggerGpsButtonPress() {
		gpsButtonPressStartNanos = System.nanoTime();
	}

	private static float getGpsButtonPressProgress() {
		if(gpsButtonPressStartNanos == 0L) return -1.0F;
		long elapsed = System.nanoTime() - gpsButtonPressStartNanos;
		if(elapsed < 0L || elapsed >= GPS_BUTTON_PRESS_DURATION_NANOS) {
			gpsButtonPressStartNanos = 0L;
			return -1.0F;
		}
		return elapsed / (float) GPS_BUTTON_PRESS_DURATION_NANOS;
	}

	private static float[] rigPointToCamera(float x, float y, float z,
			float px, float py, float pz, float yaw, float pitch, float roll, float scale) {
		double vx = x * scale, vy = y * scale, vz = z * scale;
		double c = Math.cos(Math.toRadians(roll)), s = Math.sin(Math.toRadians(roll));
		double nx = vx * c - vy * s, ny = vx * s + vy * c;
		vx = nx; vy = ny;
		c = Math.cos(Math.toRadians(pitch)); s = Math.sin(Math.toRadians(pitch));
		double ny2 = vy * c - vz * s, nz2 = vy * s + vz * c;
		vy = ny2; vz = nz2;
		c = Math.cos(Math.toRadians(yaw)); s = Math.sin(Math.toRadians(yaw));
		double nx3 = vx * c + vz * s, nz3 = -vx * s + vz * c;
		vx = nx3; vz = nz3;
		return new float[]{(float)(px + vx), (float)(py + vy), (float)(pz + vz)};
	}

	private static final float FLAMER_SPRINT_PIVOT_X = 0.604F;
	private static final float FLAMER_SPRINT_PIVOT_Y = -0.738F;
	private static final float FLAMER_SPRINT_PIVOT_Z = -0.497F;

	private static final float FLAMER_LEFT_REST_X = 0.08F;
	private static final float FLAMER_LEFT_REST_Y = 0.12F;
	private static final float FLAMER_LEFT_REST_Z = 1.3F;
	private static final float FLAMER_TANK_CENTER_X = -0.6F;
	private static final float FLAMER_TANK_CENTER_Y = 0.04644F;
	private static final float FLAMER_TANK_CENTER_Z = 2.21271F;
	private static final float FLAMER_TANK_AXIS_X = 0.0F;
	private static final float FLAMER_TANK_AXIS_Y = 0.70710678F;
	private static final float FLAMER_TANK_AXIS_Z = -0.70710678F;
	private static final float FLAMER_TANK_GRIP_X = -0.25F;
	private static final float FLAMER_TANK_GRIP_Y = 0.25F;
	private static final float FLAMER_TANK_GRIP_Z = 1.75F;
	private static final float FLAMER_TANK_OFFSCREEN_SHIFT = 7.0F;
	private static boolean wasFlamerReloading = false;
	private static boolean flamerHadTank = false;
	private static long flamerReloadStartNanos = 0L;
	private static int flamerReloadTankType = 0;

	private static void renderFlamer(EntityPlayer player, RenderSpecificHandEvent event, ItemStack stack) {
		long now = System.nanoTime();
		float dt = lastFrameNanos == 0L ? 0.016F : MathHelper.clamp((now - lastFrameNanos) / 1.0E9F, 0.0F, 0.1F);
		lastFrameNanos = now;
		float smooth = 1.0F - (float) Math.exp(-dt * 12.0F);
		boolean aiming = HbmKeybinds.isGunAiming(player);
		boolean reloading = ItemGunBase.getIsReloading(stack);

		if(reloading && !wasFlamerReloading) {
			flamerReloadStartNanos = now;
			flamerHadTank = ItemGunBase.hasFlamerTank(stack);
			flamerReloadTankType = ((ItemGunBase) stack.getItem()).findAmmoTypeForReload(player);
			if(flamerReloadTankType < 0) {
				flamerReloadTankType = ItemGunBase.getMagType(stack);
			}
		}
		float reloadProgress = 0.0F;
		if(reloading) {
			int durationTicks = Math.max(1, ((ItemGunBase) stack.getItem()).mainConfig.reloadDuration);
			float durationSeconds = Math.max(0.5F, (durationTicks + 1) / 20.0F);
			reloadProgress = MathHelper.clamp((now - flamerReloadStartNanos) / 1.0E9F / durationSeconds, 0.0F, 1.0F);
		}
		wasFlamerReloading = reloading;

		float targetAim = aiming && !reloading ? 1.0F : 0.0F;
		float targetSprint = player.isSprinting() && !aiming && !reloading ? 1.0F : 0.0F;
		aimBlend += (targetAim - aimBlend) * smooth;
		sprintBlend += (targetSprint - sprintBlend) * smooth;

		// Tank pose during the reload animation:
		// unscrew the empty tank, pull it off-screen, bring in a fresh tank and screw it back on.
		boolean tankVisible = false;
		ResourceLocation tankTexture = ResourceManager.flamer_tank_empty;
		float tankAngle = 0.0F;
		float tankShift = 0.0F;
		if(reloading) {
			if(reloadProgress < 0.44F) {
				tankVisible = flamerHadTank;
				tankTexture = ResourceManager.flamer_tank_empty;
				if(reloadProgress >= 0.12F && reloadProgress < 0.28F) {
					float t = smoothStep((reloadProgress - 0.12F) / 0.16F);
					tankAngle = -720.0F * t;
					tankShift = 0.25F * t;
				} else if(reloadProgress >= 0.28F) {
					float t = smoothStep((reloadProgress - 0.28F) / 0.16F);
					tankAngle = -720.0F;
					tankShift = lerp(0.25F, FLAMER_TANK_OFFSCREEN_SHIFT, t);
				}
			} else if(reloadProgress < 0.52F) {
				tankVisible = false;
				tankAngle = -720.0F;
				tankShift = FLAMER_TANK_OFFSCREEN_SHIFT;
			} else {
				tankVisible = true;
				tankTexture = ItemRenderWeaponObj.getFlamerTankTexture(flamerReloadTankType);
				if(reloadProgress < 0.68F) {
					float t = smoothStep((reloadProgress - 0.52F) / 0.16F);
					tankAngle = -720.0F;
					tankShift = lerp(FLAMER_TANK_OFFSCREEN_SHIFT, 0.25F, t);
				} else if(reloadProgress < 0.88F) {
					float t = smoothStep((reloadProgress - 0.68F) / 0.20F);
					tankAngle = -720.0F * (1.0F - t);
					tankShift = lerp(0.25F, 0.0F, t);
				} else {
					tankAngle = 0.0F;
					tankShift = 0.0F;
				}
			}
		} else {
			tankVisible = ItemGunBase.getMag(stack) > 0 || ItemGunBase.hasFlamerTank(stack);
			tankTexture = ItemGunBase.getMag(stack) > 0 ? ItemRenderWeaponObj.getFlamerTankTexture(stack) : ResourceManager.flamer_tank_empty;
		}

		// Left hand follows the tank while it is being removed/installed.
		float leftModelX = FLAMER_LEFT_REST_X;
		float leftModelY = FLAMER_LEFT_REST_Y;
		float leftModelZ = FLAMER_LEFT_REST_Z;
		if(reloading) {
			float[] grip = transformFlamerTankPoint(FLAMER_TANK_GRIP_X, FLAMER_TANK_GRIP_Y, FLAMER_TANK_GRIP_Z, tankAngle, tankShift);
			if(flamerHadTank) {
				if(reloadProgress < 0.12F) {
					float t = smoothStep(reloadProgress / 0.12F);
					leftModelX = lerp(leftModelX, grip[0], t);
					leftModelY = lerp(leftModelY, grip[1], t);
					leftModelZ = lerp(leftModelZ, grip[2], t);
				} else if(reloadProgress < 0.88F) {
					leftModelX = grip[0];
					leftModelY = grip[1];
					leftModelZ = grip[2];
				} else {
					float t = smoothStep((reloadProgress - 0.88F) / 0.12F);
					leftModelX = lerp(grip[0], leftModelX, t);
					leftModelY = lerp(grip[1], leftModelY, t);
					leftModelZ = lerp(grip[2], leftModelZ, t);
				}
			} else {
				if(reloadProgress >= 0.44F && reloadProgress < 0.52F) {
					float t = smoothStep((reloadProgress - 0.44F) / 0.08F);
					float[] off = transformFlamerTankPoint(FLAMER_TANK_GRIP_X, FLAMER_TANK_GRIP_Y, FLAMER_TANK_GRIP_Z, -720.0F, FLAMER_TANK_OFFSCREEN_SHIFT);
					leftModelX = lerp(leftModelX, off[0], t);
					leftModelY = lerp(leftModelY, off[1], t);
					leftModelZ = lerp(leftModelZ, off[2], t);
				} else if(reloadProgress >= 0.52F && reloadProgress < 0.88F) {
					leftModelX = grip[0];
					leftModelY = grip[1];
					leftModelZ = grip[2];
				} else if(reloadProgress >= 0.88F) {
					float t = smoothStep((reloadProgress - 0.88F) / 0.12F);
					float[] mount = transformFlamerTankPoint(FLAMER_TANK_GRIP_X, FLAMER_TANK_GRIP_Y, FLAMER_TANK_GRIP_Z, 0.0F, 0.0F);
					leftModelX = lerp(mount[0], leftModelX, t);
					leftModelY = lerp(mount[1], leftModelY, t);
					leftModelZ = lerp(mount[2], leftModelZ, t);
				}
			}
		}

		GlStateManager.pushMatrix();
		GlStateManager.pushAttrib();
		try {
			GlStateManager.disableCull();
			GlStateManager.enableRescaleNormal();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableLighting();

			// Keep the flamethrower in its existing first-person transform (idle + the original aim offset),
			// with the same downward carry pose as the shotguns while sprinting.
			GlStateManager.pushMatrix();
			try {
				applyFlamerTransform(aimBlend, sprintBlend);
				renderFlamerModelWithTank(tankVisible, tankTexture, tankAngle, tankShift);
			} finally {
				GlStateManager.popMatrix();
			}

			// Hand anchors: rear grip in the right hand; left hand forward on the front grip,
			// kept to the side of the tank so its fuel texture stays visible.
			float[] rightHand = flamerPointToCamera(0.0F, 0.1F, -0.935F, aimBlend, sprintBlend);
			float[] leftHand = flamerPointToCamera(leftModelX, leftModelY, leftModelZ, aimBlend, sprintBlend);

			GlStateManager.enableTexture2D();
			GlStateManager.enableLighting();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			ArmVisuals visuals = getArmVisuals(player);
			renderArm(visuals, true, leftHand[0], leftHand[1], leftHand[2], -0.45F, -0.48F, 0.42F, 1.0F);
			renderArm(visuals, false, rightHand[0], rightHand[1], rightHand[2], 0.32F, -0.42F, 0.38F, 1.0F);
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableCull();
			GlStateManager.disableRescaleNormal();
			GlStateManager.popAttrib();
			GlStateManager.popMatrix();
		}
	}

	private static void renderFlamerModelWithTank(boolean tankVisible, ResourceLocation tankTexture, float tankAngle, float tankShift) {
		Minecraft mc = Minecraft.getMinecraft();
		mc.getTextureManager().bindTexture(ResourceManager.flamer_tex);
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		ResourceManager.flamer.renderOnly("Body");
		if(tankVisible) {
			GlStateManager.pushMatrix();
			try {
				applyFlamerTankTransform(tankAngle, tankShift);
				mc.getTextureManager().bindTexture(tankTexture);
				ResourceManager.flamer.renderPart("Tank");
				mc.getTextureManager().bindTexture(ResourceManager.flamer_tex);
				ResourceManager.flamer.renderPart("TankCap");
			} finally {
				GlStateManager.popMatrix();
			}
		}
		GlStateManager.shadeModel(GL11.GL_FLAT);
	}

	private static void applyFlamerTankTransform(float angleDeg, float shift) {
		if(Math.abs(angleDeg) < 1.0E-4F && Math.abs(shift) < 1.0E-4F) return;
		GlStateManager.translate(-FLAMER_TANK_AXIS_X * shift, -FLAMER_TANK_AXIS_Y * shift, -FLAMER_TANK_AXIS_Z * shift);
		GlStateManager.translate(FLAMER_TANK_CENTER_X, FLAMER_TANK_CENTER_Y, FLAMER_TANK_CENTER_Z);
		GlStateManager.rotate(angleDeg, FLAMER_TANK_AXIS_X, FLAMER_TANK_AXIS_Y, FLAMER_TANK_AXIS_Z);
		GlStateManager.translate(-FLAMER_TANK_CENTER_X, -FLAMER_TANK_CENTER_Y, -FLAMER_TANK_CENTER_Z);
	}

	private static float[] transformFlamerTankPoint(float x, float y, float z, float angleDeg, float shift) {
		float dx = x - FLAMER_TANK_CENTER_X;
		float dy = y - FLAMER_TANK_CENTER_Y;
		float dz = z - FLAMER_TANK_CENTER_Z;
		float angle = (float) Math.toRadians(angleDeg);
		float cos = (float) Math.cos(angle);
		float sin = (float) Math.sin(angle);
		float dot = FLAMER_TANK_AXIS_X * dx + FLAMER_TANK_AXIS_Y * dy + FLAMER_TANK_AXIS_Z * dz;
		float crossX = FLAMER_TANK_AXIS_Y * dz - FLAMER_TANK_AXIS_Z * dy;
		float crossY = FLAMER_TANK_AXIS_Z * dx - FLAMER_TANK_AXIS_X * dz;
		float crossZ = FLAMER_TANK_AXIS_X * dy - FLAMER_TANK_AXIS_Y * dx;
		float rx = dx * cos + crossX * sin + FLAMER_TANK_AXIS_X * dot * (1.0F - cos);
		float ry = dy * cos + crossY * sin + FLAMER_TANK_AXIS_Y * dot * (1.0F - cos);
		float rz = dz * cos + crossZ * sin + FLAMER_TANK_AXIS_Z * dot * (1.0F - cos);
		return new float[]{
				FLAMER_TANK_CENTER_X + rx - FLAMER_TANK_AXIS_X * shift,
				FLAMER_TANK_CENTER_Y + ry - FLAMER_TANK_AXIS_Y * shift,
				FLAMER_TANK_CENTER_Z + rz - FLAMER_TANK_AXIS_Z * shift
		};
	}

	private static float smoothStep(float t) {
		t = MathHelper.clamp(t, 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}

	private static void applyFlamerTransform(float aim, float sprint) {
		if(sprint > 0.0001F) {
			applyFlamerSprintPose(sprint);
		}
		// Matches the original ItemRenderWeaponObj first-person flamethrower transforms.
		GlStateManager.translate(0.56F, -0.52F, -0.72F);
		GlStateManager.translate(1.13F * 0.0625F, 3.2F * 0.0625F, 1.13F * 0.0625F);
		GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(25.0F, 0.0F, 0.0F, 1.0F);
		GlStateManager.scale(0.68F, 0.68F, 0.68F);
		GlStateManager.translate(-0.5F, -0.5F, 0.0F);
		GlStateManager.translate(0.0F, aim * 0.15F, aim * 0.53F);
		GlStateManager.rotate(265.0F, 0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(-25.0F, 1.0F, 0.0F, 0.0F);
		GlStateManager.scale(0.5F, 0.5F, 0.5F);
	}

	private static void applyFlamerSprintPose(float blend) {
		// Camera-space lower-carry pose, rotating around the rear grip like the shotgun rigs.
		GlStateManager.translate(-0.20F * blend, -0.14F * blend, 0.03F * blend);
		GlStateManager.translate(FLAMER_SPRINT_PIVOT_X, FLAMER_SPRINT_PIVOT_Y, FLAMER_SPRINT_PIVOT_Z);
		GlStateManager.rotate(20.0F * blend, 0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(-12.0F * blend, 1.0F, 0.0F, 0.0F);
		GlStateManager.rotate(-18.0F * blend, 0.0F, 0.0F, 1.0F);
		GlStateManager.translate(-FLAMER_SPRINT_PIVOT_X, -FLAMER_SPRINT_PIVOT_Y, -FLAMER_SPRINT_PIVOT_Z);
	}

	private static float[] flamerPointToCamera(float x, float y, float z, float aim, float sprint) {
		// Apply the same transform chain as applyFlamerTransform to a model-space point.
		float s = 0.5F;
		x *= s; y *= s; z *= s;
		float c = (float) Math.cos(Math.toRadians(-25.0D));
		float sn = (float) Math.sin(Math.toRadians(-25.0D));
		float y1 = y * c - z * sn;
		float z1 = y * sn + z * c;
		float x1 = x; y = y1; z = z1;
		c = (float) Math.cos(Math.toRadians(265.0D));
		sn = (float) Math.sin(Math.toRadians(265.0D));
		float x2 = x * c + z * sn;
		float z2 = -x * sn + z * c;
		x = x2; z = z2;
		y += aim * 0.15F;
		z += aim * 0.53F;
		x -= 0.5F; y -= 0.5F;
		s = 0.68F;
		x *= s; y *= s; z *= s;
		c = (float) Math.cos(Math.toRadians(25.0D));
		sn = (float) Math.sin(Math.toRadians(25.0D));
		float x3 = x * c - y * sn;
		float y3 = x * sn + y * c;
		x = x3; y = y3;
		c = (float) Math.cos(Math.toRadians(-90.0D));
		sn = (float) Math.sin(Math.toRadians(-90.0D));
		float x4 = x * c + z * sn;
		float z4 = -x * sn + z * c;
		x = x4; z = z4;
		x += 1.13F * 0.0625F;
		y += 3.2F * 0.0625F;
		z += 1.13F * 0.0625F;
		x += 0.56F;
		y -= 0.52F;
		z -= 0.72F;

		if(sprint > 0.0001F) {
			float px = x - FLAMER_SPRINT_PIVOT_X;
			float py = y - FLAMER_SPRINT_PIVOT_Y;
			float pz = z - FLAMER_SPRINT_PIVOT_Z;
			// Rz(-18 * sprint)
			float roll = (float) Math.toRadians(-18.0D * sprint);
			float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
			float rx = px * cr - py * sr;
			float ry = px * sr + py * cr;
			px = rx; py = ry;
			// Rx(-12 * sprint)
			float pitch = (float) Math.toRadians(-12.0D * sprint);
			float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
			float ry2 = py * cp - pz * sp;
			float rz2 = py * sp + pz * cp;
			py = ry2; pz = rz2;
			// Ry(20 * sprint)
			float yaw = (float) Math.toRadians(20.0D * sprint);
			float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
			float rx2 = px * cy + pz * sy;
			float rz3 = -px * sy + pz * cy;
			px = rx2; pz = rz3;
			x = px + FLAMER_SPRINT_PIVOT_X - 0.20F * sprint;
			y = py + FLAMER_SPRINT_PIVOT_Y - 0.14F * sprint;
			z = pz + FLAMER_SPRINT_PIVOT_Z + 0.03F * sprint;
		}
		return new float[]{x, y, z};
	}

	private static void renderJShotgun(EntityPlayer player, ItemStack stack, AnimationWrapper reload, boolean reloadActive, float reloadArmAlpha) {
		Minecraft mc = Minecraft.getMinecraft();
		int mag = ItemGunBase.getMag(stack);
		EnumHand hand = EnumHand.MAIN_HAND;
		float time = HbmAnimations.getTimeDifference("JS_RECOIL", hand);
		float timeMax = 0.0375F;
		boolean flashShader = time > 0 && time < timeMax;
		if(flashShader) {
			ResourceManager.flash_lmap.use();
			GlStateManager.setActiveTexture(GLCompat.GL_TEXTURE0 + 3);
			mc.getTextureManager().bindTexture(ResourceManager.jshotgun_lmap);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
			ResourceManager.flash_lmap.uniform1i("flash_map", 3);
			GlStateManager.setActiveTexture(GLCompat.GL_TEXTURE0);
		}
		mc.renderEngine.bindTexture(ResourceManager.jshotgun_tex);
		AnimationWrapper activeReload = null;
		if(reload != null && reload != AnimationWrapper.EMPTY) {
			if(reloadActive) {
				activeReload = reload;
			} else if(reloadArmAlpha > 0.001F) {
				// Hold the final animation frame while the reload arms fade back into the regular rig hands.
				activeReload = new AnimationWrapper(reload.startTime, reload.speedScale, reload.anim).onEnd(new EndResult(EndType.STAY));
			}
		}
		ResourceManager.jshotgun.controller.setAnim(activeReload != null ? activeReload : AnimationWrapper.EMPTY);
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		ResourceManager.jshotgun.renderAnimated(System.currentTimeMillis(), (prevFrame, currentFrame, model, diffN, modelName) -> {
			if(prevFrame == 9 && currentFrame == 10) {
				mc.getSoundHandler().playSound(PositionedSoundRecord.getRecord(HBMSoundHandler.jsg_reload0, 1F, 0.15F));
			}
			if(prevFrame == 45 && currentFrame == 46) {
				mc.getSoundHandler().playSound(PositionedSoundRecord.getRecord(HBMSoundHandler.jsg_reload1, 1F, 0.15F));
			}
			if(modelName.startsWith("Main")) {
				ItemRenderJShotgun.firstPersonFlashlightPos = RenderHelper.project(1.31674F, -8.20808F, -1.57076F);
				ItemRenderJShotgun.flashlightDirection = BobMathUtil.viewFromLocal(new Vector4f(0, -1, 0, 0))[0];
			}
			if(modelName.startsWith("Flash")) {
				if(flashShader) {
					boolean left = mag == 1 || mag == 2;
					if((left && modelName.equals("Flash1")) || (!left && modelName.equals("Flash2"))) {
						mc.getTextureManager().bindTexture(ResourceManager.mflash);
						HbmShaderManager2.releaseShader();
						GlStateManager.enableBlend();
						GlStateManager.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE);
						float prevLx = OpenGlHelper.lastBrightnessX;
						float prevLy = OpenGlHelper.lastBrightnessY;
						OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
						GlStateManager.disableLighting();
						GlStateManager.depthMask(false);
						GlStateManager.disableCull();
						GL11.glCallList(model);
						GlStateManager.enableCull();
						GlStateManager.enableLighting();
						GlStateManager.depthMask(true);
						OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLx, prevLy);
						GlStateManager.disableBlend();
						ResourceManager.flash_lmap.use();
						ResourceManager.flash_lmap.uniform1i("flash_map", 3);
					}
				}
				return true;
			}
			if(modelName.startsWith("rightArm") || modelName.startsWith("leftArm")) {
				if(reloadArmAlpha > 0.001F) {
					// Replace the baked arm boxes with the actual worn armor model (or the player model when bare).
					if(modelName.equals("leftArm")) {
						renderReloadArm(player, true, reloadArmAlpha);
					} else if(modelName.equals("rightArm")) {
						renderReloadArm(player, false, reloadArmAlpha);
					}
				}
				return true;
			}
			mc.getTextureManager().bindTexture(ResourceManager.jshotgun_tex);
			if(modelName.startsWith("Boolet")) {
				return !reloadActive;
			}
			return false;
		});
		if(flashShader) {
			HbmShaderManager2.releaseShader();
		}
		GlStateManager.shadeModel(GL11.GL_FLAT);
	}

	private static void renderReloadArm(EntityPlayer player, boolean leftArm, float alpha) {
		ArmVisuals visuals = getArmVisuals(player);
		Minecraft mc = Minecraft.getMinecraft();
		boolean blend = alpha < 0.999F;
		boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
		if(blend) {
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA);
		}
		GlStateManager.pushMatrix();
		try {
			float side = leftArm ? 1.0F : -1.0F;
			// Align the armor/player arm model (pivot at shoulder, +Y toward the hand) with the model's built-in arm node (-Y toward the hand).
			GlStateManager.translate(side * 0.0625F, -1.0F / 24.0F, 0.0F);
			// Tilt from the shoulder toward the loading port, matching the bent forearm and the shell's rest position in the hand.
			GlStateManager.translate(0.0F, 0.125F, 0.0F);
			GlStateManager.rotate(-19.0F, 1.0F, 0.0F, 0.0F);
			GlStateManager.translate(0.0F, -0.125F, 0.0F);
			GlStateManager.scale(1.0F, 4.0F / 3.0F, 1.0F);
			GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
			boolean provider = visuals.armor && visuals.model instanceof IFirstPersonArmProvider;
			if(provider) {
				// Normalize OBJ armor arms (authored in full body model coordinates) to the shoulder origin.
				GlStateManager.translate(side * -6.5F * 0.0625F, -2.0F * 0.0625F, 0.0F);
			}
			GlStateManager.enableTexture2D();
			GlStateManager.enableLighting();
			GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
			mc.getTextureManager().bindTexture(visuals.texture);
			if(provider) {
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
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.popMatrix();
			if(blend && !wasBlend) {
				GlStateManager.disableBlend();
			}
		}
	}

	private static void drawMuzzleFlash(EntityPlayer player, float px, float py, float pz,
			float yaw, float pitch, float roll, float gunScale, float recoil,
			float muzzleX, float muzzleY, float muzzleZ, float recoilOffset) {
		float lx = muzzleX;
		float ly = muzzleY;
		float lz = muzzleZ + recoilOffset;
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
			// Fullbright lightmap so the muzzle flash is not darkened by the surrounding world light at night.
			buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_LMAP_COLOR);
			buf.pos(-size, -size, 0.0D).tex(u1, v2).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
			buf.pos(size, -size, 0.0D).tex(u2, v2).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
			buf.pos(size, size, 0.0D).tex(u2, v1).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
			buf.pos(-size, size, 0.0D).tex(u1, v1).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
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

	private static final float[] RELOAD_TIMES = new float[] {0.00F, 0.10F, 0.34F, 0.50F, 0.62F, 0.82F};
	private static final float[][] RELOAD_POSITIONS = new float[][] {
			{0.35F, -0.95F, 0.15F},
			{0.22F, -0.55F, 0.05F},
			{0.05F, -0.16F, -0.22F},
			{0.07F, -0.18F, -0.40F},
			{0.05F, -0.16F, -0.22F},
			{0.28F, -0.75F, 0.08F}
	};

	private static float[] sampleReloadPath(float phase) {
		// Periodic Catmull-Rom spline: smooth cyclic hand motion without stopping at each keyframe.
		int n = RELOAD_TIMES.length;
		float p = MathHelper.clamp(phase, 0.0F, 1.0F);
		int i = n - 1;
		for(int k = 0; k < n; k++) {
			if(p < RELOAD_TIMES[k]) {
				i = (k - 1 + n) % n;
				break;
			}
		}
		int j = (i + 1) % n;
		float t0 = RELOAD_TIMES[i];
		float t1 = j == 0 ? RELOAD_TIMES[0] + 1.0F : RELOAD_TIMES[j];
		if(i == n - 1 && p < RELOAD_TIMES[0]) t0 = RELOAD_TIMES[n - 1] - 1.0F;
		float u = MathHelper.clamp((p - t0) / (t1 - t0), 0.0F, 1.0F);
		float[] h = hermite(p, i, j, t0, t1, u);
		return h;
	}

	private static float[] hermite(float p, int i, int j, float t0, float t1, float u) {
		int n = RELOAD_TIMES.length;
		int ip = (i - 1 + n) % n;
		int jn = (j + 1) % n;
		float ti = RELOAD_TIMES[i];
		float tj = j == 0 ? RELOAD_TIMES[0] + 1.0F : RELOAD_TIMES[j];
		float tPrev = i == 0 ? RELOAD_TIMES[n - 1] - 1.0F : RELOAD_TIMES[i - 1];
		float tNext = j == n - 1 ? RELOAD_TIMES[0] + 1.0F : RELOAD_TIMES[j + 1];
		if(j == 0) tNext = RELOAD_TIMES[1] + 1.0F;

		float[] pi = RELOAD_POSITIONS[i];
		float[] pj = RELOAD_POSITIONS[j];
		float[] pPrev = RELOAD_POSITIONS[ip];
		float[] pNext = RELOAD_POSITIONS[jn];
		float dt = t1 - t0;
		float h00 = 2.0F * u * u * u - 3.0F * u * u + 1.0F;
		float h10 = u * u * u - 2.0F * u * u + u;
		float h01 = -2.0F * u * u * u + 3.0F * u * u;
		float h11 = u * u * u - u * u;
		float[] out = new float[3];
		for(int c = 0; c < 3; c++) {
			float m0 = (pj[c] - pPrev[c]) / Math.max(0.001F, tj - tPrev);
			float m1 = (pNext[c] - pi[c]) / Math.max(0.001F, tNext - ti);
			out[c] = h00 * pi[c] + h10 * dt * m0 + h01 * pj[c] + h11 * dt * m1;
		}
		return out;
	}

	private static void drawShotgunShell(float x, float y, float z) {
		float length = 0.16F;
		float baseLength = 0.05F;
		float radius = 0.026F;
		float baseRadius = 0.030F;
		int sides = 10;
		float zFront = z - length * 0.5F;
		float zBrass = z + length * 0.5F - baseLength;
		float zBack = z + length * 0.5F;

		GlStateManager.pushAttrib();
		try {
			GlStateManager.disableTexture2D();
			GlStateManager.disableLighting();
			GlStateManager.enableBlend();
			GlStateManager.tryBlendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ONE, DestFactor.ZERO);
			GlStateManager.depthMask(true);
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.disableCull();

			Tessellator tess = Tessellator.getInstance();
			BufferBuilder buf = tess.getBuffer();
			buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
			for(int i = 0; i < sides; i++) {
				double a0 = Math.PI * 2.0D * i / sides;
				double a1 = Math.PI * 2.0D * (i + 1) / sides;
				double c0 = Math.cos(a0), s0 = Math.sin(a0);
				double c1 = Math.cos(a1), s1 = Math.sin(a1);
				// red hull
				addCylinderSide(buf, x, y, c0, s0, c1, s1, radius, zFront, zBrass, 190, 25, 22);
				// brass base
				addCylinderSide(buf, x, y, c0, s0, c1, s1, baseRadius, zBrass, zBack, 214, 168, 62);
				// dark rim at the back
				addCylinderSide(buf, x, y, c0, s0, c1, s1, baseRadius * 0.98F, zBack, zBack - 0.012F, 120, 90, 35);
			}
			// front crimp cap (dark red)
			for(int i = 0; i < sides; i++) {
				double a0 = Math.PI * 2.0D * i / sides;
				double a1 = Math.PI * 2.0D * (i + 1) / sides;
				buf.pos(x, y, zFront).color(110, 15, 12, 255).endVertex();
				buf.pos(x + Math.cos(a1) * radius, y + Math.sin(a1) * radius, zFront).color(110, 15, 12, 255).endVertex();
				buf.pos(x + Math.cos(a0) * radius, y + Math.sin(a0) * radius, zFront).color(110, 15, 12, 255).endVertex();
				buf.pos(x, y, zFront).color(110, 15, 12, 255).endVertex();
			}
			tess.draw();
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.enableCull();
			GlStateManager.enableTexture2D();
			GlStateManager.enableLighting();
			GlStateManager.disableBlend();
			GlStateManager.popAttrib();
		}
	}

	private static void addCylinderSide(BufferBuilder buf, float x, float y,
			double c0, double s0, double c1, double s1, float radius, float z0, float z1,
			int r, int g, int b) {
		buf.pos(x + c0 * radius, y + s0 * radius, z0).color(r, g, b, 255).endVertex();
		buf.pos(x + c1 * radius, y + s1 * radius, z0).color(r, g, b, 255).endVertex();
		buf.pos(x + c1 * radius, y + s1 * radius, z1).color(r, g, b, 255).endVertex();
		buf.pos(x + c0 * radius, y + s0 * radius, z1).color(r, g, b, 255).endVertex();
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
			float handX, float handY, float handZ, float shoulderOffsetX, float shoulderOffsetY, float shoulderOffsetZ, float alpha) {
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
		boolean blend = alpha < 0.999F;
		boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
		if(blend) {
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA);
		}

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(px, py, pz);
			GlStateManager.rotate(phi, 1.0F, 0.0F, 0.0F);
			GlStateManager.rotate(theta, 0.0F, 0.0F, 1.0F);
			GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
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
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.popMatrix();
			if(blend && !wasBlend) {
				GlStateManager.disableBlend();
			}
		}
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}
}
