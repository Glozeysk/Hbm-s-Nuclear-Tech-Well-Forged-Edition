package com.hbm.handler;

import org.lwjgl.opengl.GL11;

import com.hbm.items.ModItems;
import com.hbm.items.weapon.ItemGunBase;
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
	private static float reloadBlend = 0.0F;
	private static long lastFrameNanos = 0L;
	private static long reloadLoopStartNanos = 0L;
	private static boolean wasReloading = false;

	private static final float GUN_SCALE = 0.24F;
	private static final float AIM_SCALE = 0.32F;
	private static final float KS23_SCALE = 0.72F;
	private static final float KS23_AIM_SCALE = 0.95F;
	private static final double[] ZERO = new double[]{0, 0, 0};
	private static ModelPlayer classicModel;
	private static ModelPlayer slimModel;

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void onRenderSpecificHand(RenderSpecificHandEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		EntityPlayer player = mc.player;
		if(player == null || event.getPartialTicks() < 0) return;

		ItemStack main = player.getHeldItem(EnumHand.MAIN_HAND);
		ItemStack off = player.getHeldItem(EnumHand.OFF_HAND);

		if(main.getItem() == ModItems.gun_sauer || main.getItem() == ModItems.gun_ks23) {
			if(event.getHand() == EnumHand.MAIN_HAND) {
				event.setCanceled(true);
				renderFirstPerson(player, event, main, main.getItem() == ModItems.gun_ks23);
			} else if(off.isEmpty()) {
				event.setCanceled(true); // both arms are rendered as part of the weapon rig
			}
		}
	}

	private static void renderFirstPerson(EntityPlayer player, RenderSpecificHandEvent event, ItemStack stack, boolean ks23) {
		float partialTicks = event.getPartialTicks();
		boolean aiming = HbmKeybinds.isGunAiming(player);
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

		float baseScale = ks23 ? KS23_SCALE : GUN_SCALE;
		float aimScale = ks23 ? KS23_AIM_SCALE : AIM_SCALE;

		float walk = player.distanceWalkedModified + (player.distanceWalkedModified - player.prevDistanceWalkedModified) * partialTicks;
		float time = player.ticksExisted + partialTicks;

		// Idle / aim / sprint pose in camera space (1 unit = 1 block).
		float idleX = ks23 ? 0.36F : 0.42F;
		float idleY = ks23 ? -0.22F : -0.40F;
		float idleZ = ks23 ? -0.55F : -0.45F;
		float idleYaw = ks23 ? -8.0F : -11.0F, idlePitch = ks23 ? 2.0F : 1.0F, idleRoll = ks23 ? -4.0F : -5.0F;

		// Align the top sight line with the screen center while aiming (crosshair is hidden for guns with sights).
		float topY = ks23 ? 0.19F : 1.06F;
		float aimX = 0.0F, aimY = -topY * aimScale, aimZ = -0.82F;
		float aimYaw = 0.0F, aimPitch = 0.0F, aimRoll = 0.0F;

		// Centered, lowered carry pose while sprinting; pulled closer to the player's body.
		float sprintX = ks23 ? 0.18F : 0.20F;
		float sprintY = ks23 ? -0.24F : -0.34F;
		float sprintZ = ks23 ? -0.54F : -0.50F;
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

		// KS-23 reloading (TaCZ-style): tilt the gun to the left, pull shells from below the screen
		// into the loading port one by one, and let the hand return to the fore-end when the reload ends.
		if(reloadBlend > 0.001F) {
			px += reloadBlend * 0.03F;
			py += reloadBlend * 0.02F;
			pz += reloadBlend * 0.03F;
			yaw += reloadBlend * 4.0F;
			pitch += reloadBlend * 6.0F;
			roll += reloadBlend * -42.0F;
		}

		float gunScale = lerp(baseScale, aimScale, aimBlend);

		EnumHand hand = EnumHand.MAIN_HAND;
		String recoilBus = ks23 ? "KS23_RECOIL" : "SAUER_RECOIL";
		double[] recoil = HbmAnimations.getRelevantTransformation(recoilBus, hand);
		double[] tilt = ks23 ? ZERO : HbmAnimations.getRelevantTransformation("SAUER_TILT", hand);
		double[] cock = ks23 ? ZERO : HbmAnimations.getRelevantTransformation("SAUER_COCK", hand);
		double[] eject = ks23 ? ZERO : HbmAnimations.getRelevantTransformation("SAUER_SHELL_EJECT", hand);
		double recoilMultiplier = ks23 ? 0.5D : 2.5D;
		double recoilOffset = recoil[0] * recoilMultiplier;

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
			if(recoil[0] > 0.02D) {
				float muzzleY = ks23 ? 0.13F : 0.72F;
				float muzzleZ = ks23 ? -1.42F : -5.05F;
				drawMuzzleFlash(player, px, py, pz, yaw, pitch, roll, gunScale, (float) recoil[0], 0.0F, muzzleY, muzzleZ, (float) recoilOffset);
			}

			// --- Hands / arms (in gun rig space so they follow sprint/aim/recoil) ---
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
