package com.hbm.render.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.projectile.EntityNapalmFire;
import com.hbm.lib.RefStrings;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.GlStateManager.DestFactor;
import net.minecraft.client.renderer.GlStateManager.SourceFactor;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Batched renderer for concrete napalm puddles.
 * Block models are cached by block state, clipped with primitive arrays and rendered by a single
 * RenderWorldLast pass using one texture bind and one GL state setup.
 */
public class RenderNapalmFire {

	private static final ResourceLocation NAPALM_FLUID_TEX = new ResourceLocation(RefStrings.MODID, "textures/blocks/forgefluid/napalm_puddle.png");
	private static final float FLUID_TILE = 0.8F;
	private static final int MAX_CLIP_VERTS = 24;
	private static final long BUILD_BUDGET_NANOS = 1_000_000L;
	private static final double MAX_RENDER_DISTANCE_SQ = 72.0D * 72.0D;

	private static final Map<Integer, DecalEntry> CACHE = new HashMap<>();
	private static final Map<IBlockState, float[]> TEMPLATE_CACHE = new HashMap<>();
	private static World cachedWorld;
	private static long lastCleanup = 0L;

	private static class DecalEntry {
		int list = -1;
		float radius = -1F;
		EntityNapalmFire entity;
	}

	private static class PointXZ {
		final float x, z;

		PointXZ(float x, float z) {
			this.x = x;
			this.z = z;
		}
	}

	private static class Blob {
		final float x, z;
		final float[] px, pz;
		final float boundRadius;
		final float minU, maxU, minV, maxV;

		Blob(float x, float z, float[] px, float[] pz, float boundRadius, float minU, float maxU, float minV, float maxV) {
			this.x = x;
			this.z = z;
			this.px = px;
			this.pz = pz;
			this.boundRadius = boundRadius;
			this.minU = minU;
			this.maxU = maxU;
			this.minV = minV;
			this.maxV = maxV;
		}
	}

	public static void renderAll(double camX, double camY, double camZ, float partialTicks) {
		Minecraft mc = Minecraft.getMinecraft();
		World world = mc.world;
		Entity view = mc.getRenderViewEntity();
		if(world == null || view == null) return;

		if(cachedWorld != world) {
			clearCaches();
			cachedWorld = world;
		}

		long now = System.currentTimeMillis();
		if(now - lastCleanup > 1000L) {
			lastCleanup = now;
			Iterator<Map.Entry<Integer, DecalEntry>> iterator = CACHE.entrySet().iterator();
			while(iterator.hasNext()) {
				DecalEntry entry = iterator.next().getValue();
				if(entry.entity == null || entry.entity.isDead || entry.entity.world != world || world.getEntityByID(entry.entity.getEntityId()) != entry.entity) {
					if(entry.list != -1) GL11.glDeleteLists(entry.list, 1);
					iterator.remove();
				}
			}
		}

		Vec3d look = view.getLook(partialTicks);
		Vec3d right = look.crossProduct(new Vec3d(0, 1, 0));
		if(right.lengthSquared() < 1.0E-6D) {
			right = new Vec3d(1, 0, 0);
		} else {
			right = right.normalize();
		}
		Vec3d up = right.crossProduct(look).normalize();
		boolean anyReady = false;
		long buildDeadline = System.nanoTime() + BUILD_BUDGET_NANOS;

		// First pass: cache/build/rebuild decal meshes within a small per-frame time budget.
		for(Entity e : world.loadedEntityList) {
			if(!(e instanceof EntityNapalmFire)) continue;
			EntityNapalmFire puddle = (EntityNapalmFire) e;
			if(puddle.isDead) continue;

			float radius = puddle.getDataManager().get(EntityNapalmFire.RADIUS);
			if(radius <= 0.01F) continue;
			if(!isPuddleVisible(puddle, radius, camX, camY, camZ, partialTicks, look, right, up)) continue;

			DecalEntry entry = CACHE.get(puddle.getEntityId());
			if(entry == null || entry.entity != puddle) {
				entry = new DecalEntry();
				entry.entity = puddle;
				CACHE.put(puddle.getEntityId(), entry);
			}
			if(Math.abs(entry.radius - radius) > 0.01F) {
				if(entry.list != -1) GL11.glDeleteLists(entry.list, 1);
				entry.list = -1;
				entry.radius = radius;
			}
			if(entry.list == -1) {
				if(System.nanoTime() >= buildDeadline) continue;
				entry.list = buildDecalList(puddle, radius);
			}
			if(entry.list != -1) anyReady = true;
		}

		if(!anyReady) return;

		GlStateManager.pushMatrix();
		try {
			GlStateManager.disableLighting();
			GlStateManager.disableCull();
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA);
			GlStateManager.depthMask(false);
			GlStateManager.enablePolygonOffset();
			GlStateManager.doPolygonOffset(-3.0F, -3.0F);
			GlStateManager.alphaFunc(GL11.GL_GREATER, 0.001F);

			Minecraft.getMinecraft().getTextureManager().bindTexture(NAPALM_FLUID_TEX);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

			for(Entity e : world.loadedEntityList) {
				if(!(e instanceof EntityNapalmFire)) continue;
				EntityNapalmFire puddle = (EntityNapalmFire) e;
				if(puddle.isDead) continue;

				DecalEntry entry = CACHE.get(puddle.getEntityId());
				if(entry == null || entry.entity != puddle || entry.list == -1) continue;
				if(!isPuddleVisible(puddle, entry.radius, camX, camY, camZ, partialTicks, look, right, up)) continue;

				int lifetime = Math.max(20, puddle.getDataManager().get(EntityNapalmFire.LIFETIME));
				float remaining = lifetime - puddle.ticksExisted - partialTicks;
				float fadeOut = MathHelper.clamp(remaining / 40F, 0F, 1F);
				float fadeIn = MathHelper.clamp((puddle.ticksExisted + partialTicks) / 4F, 0F, 1F);
				float alpha = Math.min(fadeOut, fadeIn);
				if(alpha <= 0.001F) continue;

				double px = puddle.lastTickPosX + (puddle.posX - puddle.lastTickPosX) * partialTicks;
				double py = puddle.lastTickPosY + (puddle.posY - puddle.lastTickPosY) * partialTicks;
				double pz = puddle.lastTickPosZ + (puddle.posZ - puddle.lastTickPosZ) * partialTicks;

				GlStateManager.pushMatrix();
				try {
					GlStateManager.translate(px - camX, py - camY, pz - camZ);
					GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
					GL11.glCallList(entry.list);
				} finally {
					GlStateManager.popMatrix();
				}
			}
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.disablePolygonOffset();
			GlStateManager.depthMask(true);
			GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
			GlStateManager.disableBlend();
			GlStateManager.enableCull();
			GlStateManager.enableLighting();
			GlStateManager.popMatrix();
		}
	}

	private static boolean isPuddleVisible(EntityNapalmFire puddle, float radius, double camX, double camY, double camZ,
			float partialTicks, Vec3d look, Vec3d right, Vec3d up) {
		double px = puddle.lastTickPosX + (puddle.posX - puddle.lastTickPosX) * partialTicks;
		double py = puddle.lastTickPosY + (puddle.posY - puddle.lastTickPosY) * partialTicks;
		double pz = puddle.lastTickPosZ + (puddle.posZ - puddle.lastTickPosZ) * partialTicks;
		double dx = px - camX;
		double dy = py - camY;
		double dz = pz - camZ;
		if(dx * dx + dy * dy + dz * dz > MAX_RENDER_DISTANCE_SQ) return false;

		double forward = dx * look.x + dy * look.y + dz * look.z;
		if(forward < -(radius + 4.0D)) return false;
		if(forward > 0.01D) {
			double side = Math.abs(dx * right.x + dy * right.y + dz * right.z);
			double vertical = Math.abs(dx * up.x + dy * up.y + dz * up.z);
			double margin = radius + 1.5D;
			if(side > forward * 1.45D + margin || vertical > forward * 1.25D + margin) return false;
		}
		return true;
	}

	private static void clearCaches() {
		for(DecalEntry entry : CACHE.values()) {
			if(entry.list != -1) GL11.glDeleteLists(entry.list, 1);
		}
		CACHE.clear();
		TEMPLATE_CACHE.clear();
	}

	private static List<Blob> makeBlobs(int entityId, double posX, double posZ, float radius) {
		long seed = entityId * 341873128712L ^ (long) (posX * 132897987541L) ^ (long) (posZ * 341873128712L);
		Random rand = new Random(seed);
		List<Blob> blobs = new ArrayList<>();
		boolean reduced = radius > 2.5F;

		float mainR = radius * 0.68F;
		float mainAspect = 0.82F + rand.nextFloat() * 0.45F;
		blobs.add(makeBlob(rand, 0F, 0F, mainR * mainAspect, mainR / (0.85F + (mainAspect - 0.82F) * 0.4F),
				rand.nextFloat() * (float) Math.PI * 2F, reduced ? 10 : 12 + rand.nextInt(5)));

		int count = reduced ? 4 : (radius > 2.5F ? 6 : 5);
		for(int i = 0; i < count; i++) {
			double angle = (Math.PI * 2.0D / count) * i + (rand.nextDouble() - 0.5D) * 0.9D;
			float longRadius = radius * (0.18F + rand.nextFloat() * 0.26F);
			float shortRadius = longRadius * (0.42F + rand.nextFloat() * 0.45F);
			float dist = radius * (0.32F + rand.nextFloat() * 0.42F);
			dist = Math.min(dist, Math.max(0F, radius * 1.06F - longRadius));
			float cx = (float) Math.cos(angle) * dist;
			float cz = (float) Math.sin(angle) * dist;
			float rotation = (float) angle + (rand.nextFloat() - 0.5F) * 0.85F;
			blobs.add(makeBlob(rand, cx, cz, longRadius, shortRadius, rotation, reduced ? 9 : 12 + rand.nextInt(5)));
		}

		int droplets = reduced ? 1 : 3 + rand.nextInt(3);
		for(int i = 0; i < droplets; i++) {
			double angle = rand.nextDouble() * Math.PI * 2.0D;
			float size = radius * (0.04F + rand.nextFloat() * 0.08F);
			float dist = radius * (0.72F + rand.nextFloat() * 0.36F);
			float cx = (float) Math.cos(angle) * dist;
			float cz = (float) Math.sin(angle) * dist;
			float longRadius = size * (1.0F + rand.nextFloat() * 0.9F);
			float shortRadius = size * (0.55F + rand.nextFloat() * 0.45F);
			blobs.add(makeBlob(rand, cx, cz, longRadius, shortRadius, (float) angle + (rand.nextFloat() - 0.5F) * 1.4F, 10));
		}

		return blobs;
	}

	private static Blob makeBlob(Random rand, float cx, float cz, float rx, float rz, float rotation, int points) {
		List<PointXZ> raw = new ArrayList<>(points);
		float cosRot = (float) Math.cos(rotation);
		float sinRot = (float) Math.sin(rotation);

		for(int i = 0; i < points; i++) {
			float angle = (float) (Math.PI * 2.0D * i / points);
			float jitter = 0.86F + rand.nextFloat() * 0.28F;
			float lx = (float) Math.cos(angle) * rx * jitter;
			float lz = (float) Math.sin(angle) * rz * jitter;
			raw.add(new PointXZ(cx + lx * cosRot - lz * sinRot, cz + lx * sinRot + lz * cosRot));
		}

		List<PointXZ> hull = convexHull(raw);
		if(hull.size() < 3) {
			hull = new ArrayList<>();
			for(int i = 0; i < 8; i++) {
				double angle = Math.PI * 2.0D * i / 8.0D;
				hull.add(new PointXZ(cx + (float) Math.cos(angle) * rx, cz + (float) Math.sin(angle) * rz));
			}
		}

		float[] px = new float[hull.size()];
		float[] pz = new float[hull.size()];
		float boundRadius = 0F;
		float minU = Float.POSITIVE_INFINITY, maxU = Float.NEGATIVE_INFINITY;
		float minV = Float.POSITIVE_INFINITY, maxV = Float.NEGATIVE_INFINITY;
		for(int i = 0; i < hull.size(); i++) {
			PointXZ p = hull.get(i);
			px[i] = p.x;
			pz[i] = p.z;
			float dx = p.x - cx;
			float dz = p.z - cz;
			boundRadius = Math.max(boundRadius, (float) Math.sqrt(dx * dx + dz * dz));
			minU = Math.min(minU, p.x);
			maxU = Math.max(maxU, p.x);
			minV = Math.min(minV, p.z);
			maxV = Math.max(maxV, p.z);
		}

		return new Blob(cx, cz, px, pz, boundRadius, minU, maxU, minV, maxV);
	}

	private static List<PointXZ> convexHull(List<PointXZ> points) {
		Collections.sort(points, (a, b) -> {
			int cmp = Float.compare(a.x, b.x);
			return cmp != 0 ? cmp : Float.compare(a.z, b.z);
		});

		List<PointXZ> lower = new ArrayList<>();
		for(PointXZ p : points) {
			while(lower.size() >= 2 && cross(lower.get(lower.size() - 2), lower.get(lower.size() - 1), p) <= 0F) {
				lower.remove(lower.size() - 1);
			}
			lower.add(p);
		}

		List<PointXZ> upper = new ArrayList<>();
		for(int i = points.size() - 1; i >= 0; i--) {
			PointXZ p = points.get(i);
			while(upper.size() >= 2 && cross(upper.get(upper.size() - 2), upper.get(upper.size() - 1), p) <= 0F) {
				upper.remove(upper.size() - 1);
			}
			upper.add(p);
		}

		lower.remove(lower.size() - 1);
		upper.remove(upper.size() - 1);
		lower.addAll(upper);
		return lower;
	}

	private static float cross(PointXZ o, PointXZ a, PointXZ b) {
		return (a.x - o.x) * (b.z - o.z) - (a.z - o.z) * (b.x - o.x);
	}

	private static boolean blockTouchesBlobs(int bx, int by, int bz, List<Blob> blobs, double entityX, double entityY, double entityZ, Vec3d uAxis, Vec3d vAxis) {
		double rx = bx + 0.5D - entityX;
		double ry = by + 0.5D - entityY;
		double rz = bz + 0.5D - entityZ;
		float bu = (float) (rx * uAxis.x + ry * uAxis.y + rz * uAxis.z);
		float bv = (float) (rx * vAxis.x + ry * vAxis.y + rz * vAxis.z);
		for(Blob blob : blobs) {
			float dx = bu - blob.x;
			float dz = bv - blob.z;
			float reach = blob.boundRadius + 0.9F;
			if(dx * dx + dz * dz <= reach * reach) return true;
		}
		return false;
	}

	private static float[] getStateTriangles(IBlockState state, IBakedModel model) {
		float[] cached = TEMPLATE_CACHE.get(state);
		if(cached != null) return cached;

		List<Float> values = new ArrayList<>();
		for(int sideIndex = -1; sideIndex < EnumFacing.VALUES.length; sideIndex++) {
			EnumFacing side = sideIndex < 0 ? null : EnumFacing.VALUES[sideIndex];
			List<BakedQuad> quads = model.getQuads(state, side, 0L);
			for(BakedQuad quad : quads) {
				int[] data = quad.getVertexData();
				if(data == null || data.length < 12) continue;
				int stride = data.length / 4;
				if(stride < 3) continue;

				float[] px = new float[4];
				float[] py = new float[4];
				float[] pz = new float[4];
				for(int i = 0; i < 4; i++) {
					int base = i * stride;
					px[i] = Float.intBitsToFloat(data[base]);
					py[i] = Float.intBitsToFloat(data[base + 1]);
					pz[i] = Float.intBitsToFloat(data[base + 2]);
				}

				EnumFacing face = quad.getFace();
				if(face != null) {
					Vec3d n = new Vec3d(face.getDirectionVec());
					appendTriangle(values, px[0], py[0], pz[0], px[1], py[1], pz[1], px[2], py[2], pz[2], n);
					appendTriangle(values, px[2], py[2], pz[2], px[3], py[3], pz[3], px[0], py[0], pz[0], n);
				} else {
					appendTriangleAutoNormal(values, px[0], py[0], pz[0], px[1], py[1], pz[1], px[2], py[2], pz[2]);
					appendTriangleAutoNormal(values, px[2], py[2], pz[2], px[3], py[3], pz[3], px[0], py[0], pz[0]);
				}
			}
		}

		float[] arr = new float[values.size()];
		for(int i = 0; i < arr.length; i++) arr[i] = values.get(i);
		TEMPLATE_CACHE.put(state, arr);
		return arr;
	}

	private static void appendTriangleAutoNormal(List<Float> out, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2) {
		float ex = x1 - x0, ey = y1 - y0, ez = z1 - z0;
		float fx = x2 - x0, fy = y2 - y0, fz = z2 - z0;
		float nx = ey * fz - ez * fy;
		float ny = ez * fx - ex * fz;
		float nz = ex * fy - ey * fx;
		float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if(len < 1.0E-6F) return;
		nx /= len;
		ny /= len;
		nz /= len;
		appendTriangle(out, x0, y0, z0, x1, y1, z1, x2, y2, z2, new Vec3d(nx, ny, nz));
	}

	private static void appendTriangle(List<Float> out, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, Vec3d normal) {
		out.add(x0); out.add(y0); out.add(z0);
		out.add(x1); out.add(y1); out.add(z1);
		out.add(x2); out.add(y2); out.add(z2);
		out.add((float) normal.x); out.add((float) normal.y); out.add((float) normal.z);
	}

	private static int buildDecalList(EntityNapalmFire entity, float radius) {
		World world = entity.world;
		EnumFacing face = EnumFacing.byIndex(entity.getSurfaceSide());
		Vec3d surfaceNormal = new Vec3d(face.getDirectionVec());
		Vec3d uAxis;
		Vec3d vAxis;
		if(face.getAxis() == EnumFacing.Axis.Y) {
			uAxis = new Vec3d(1, 0, 0);
			vAxis = new Vec3d(0, 0, 1);
		} else if(face.getAxis() == EnumFacing.Axis.Z) {
			uAxis = new Vec3d(1, 0, 0);
			vAxis = new Vec3d(0, 1, 0);
		} else {
			uAxis = new Vec3d(0, 0, 1);
			vAxis = new Vec3d(0, 1, 0);
		}

		List<Blob> blobs = makeBlobs(entity.getEntityId(), entity.posX, entity.posZ, radius);

		double extent = radius * 1.15D + 0.5D;
		double normalExtent = 2.0D;
		double halfX = Math.abs(uAxis.x) * extent + Math.abs(vAxis.x) * extent + Math.abs(surfaceNormal.x) * normalExtent;
		double halfY = Math.abs(uAxis.y) * extent + Math.abs(vAxis.y) * extent + Math.abs(surfaceNormal.y) * normalExtent;
		double halfZ = Math.abs(uAxis.z) * extent + Math.abs(vAxis.z) * extent + Math.abs(surfaceNormal.z) * normalExtent;

		int minX = MathHelper.floor(entity.posX - halfX);
		int maxX = MathHelper.floor(entity.posX + halfX);
		int minY = MathHelper.floor(entity.posY - halfY);
		int maxY = MathHelper.floor(entity.posY + halfY);
		int minZ = MathHelper.floor(entity.posZ - halfZ);
		int maxZ = MathHelper.floor(entity.posZ + halfZ);

		long seed = entity.getEntityId() * 2654435761L ^ (long) (entity.posX * 31.0D) ^ (long) (entity.posZ * 17.0D);
		Random texRand = new Random(seed);
		float uOffset = texRand.nextFloat() * 8.0F;
		float vOffset = texRand.nextFloat() * 8.0F;

		float[] ax = new float[MAX_CLIP_VERTS], ay = new float[MAX_CLIP_VERTS], az = new float[MAX_CLIP_VERTS];
		float[] au = new float[MAX_CLIP_VERTS], av = new float[MAX_CLIP_VERTS];
		float[] bx = new float[MAX_CLIP_VERTS], by = new float[MAX_CLIP_VERTS], bz = new float[MAX_CLIP_VERTS];
		float[] bu = new float[MAX_CLIP_VERTS], bv = new float[MAX_CLIP_VERTS];

		int list = GL11.glGenLists(1);
		if(list == 0) return -1;
		GL11.glNewList(list, GL11.GL_COMPILE);
		Tessellator tessellator = Tessellator.getInstance();
		BufferBuilder buffer = tessellator.getBuffer();
		buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_TEX_NORMAL);

		for(int bxPos = minX; bxPos <= maxX; bxPos++) {
			for(int byPos = minY; byPos <= maxY; byPos++) {
				for(int bzPos = minZ; bzPos <= maxZ; bzPos++) {
					double cxw = bxPos + 0.5D - entity.posX;
					double cyw = byPos + 0.5D - entity.posY;
					double czw = bzPos + 0.5D - entity.posZ;
					double centerN = cxw * surfaceNormal.x + cyw * surfaceNormal.y + czw * surfaceNormal.z;
					if(centerN + 0.5D < -0.85D || centerN - 0.5D > 1.15D) continue;
					if(!blockTouchesBlobs(bxPos, byPos, bzPos, blobs, entity.posX, entity.posY, entity.posZ, uAxis, vAxis)) continue;

					BlockPos pos = new BlockPos(bxPos, byPos, bzPos);
					IBlockState state = world.getBlockState(pos);
					if(state.getRenderType() != EnumBlockRenderType.MODEL) continue;
					if(!state.getMaterial().isSolid()) continue;

					state = state.getActualState(world, pos);
					if(state.getRenderType() != EnumBlockRenderType.MODEL) continue;
					float[] triangles = TEMPLATE_CACHE.get(state);
					if(triangles == null) {
						IBakedModel model = Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(state);
						if(model == null) continue;
						triangles = getStateTriangles(state, model);
					}
					float offX = bxPos - (float) entity.posX;
					float offY = byPos - (float) entity.posY;
					float offZ = bzPos - (float) entity.posZ;

					for(int t = 0; t + 11 < triangles.length; t += 12) {
						float nx = triangles[t + 9];
						float ny = triangles[t + 10];
						float nz = triangles[t + 11];
						if(nx * surfaceNormal.x + ny * surfaceNormal.y + nz * surfaceNormal.z <= 0.2D) continue;

						float x0 = triangles[t] + offX, y0 = triangles[t + 1] + offY, z0 = triangles[t + 2] + offZ;
						float x1 = triangles[t + 3] + offX, y1 = triangles[t + 4] + offY, z1 = triangles[t + 5] + offZ;
						float x2 = triangles[t + 6] + offX, y2 = triangles[t + 7] + offY, z2 = triangles[t + 8] + offZ;

						double triCenterN = ((x0 + x1 + x2) / 3.0D) * surfaceNormal.x
								+ ((y0 + y1 + y2) / 3.0D) * surfaceNormal.y
								+ ((z0 + z1 + z2) / 3.0D) * surfaceNormal.z;
						if(triCenterN < -0.85D || triCenterN > 1.15D) continue;

						float u0 = (float) (x0 * uAxis.x + y0 * uAxis.y + z0 * uAxis.z);
						float v0 = (float) (x0 * vAxis.x + y0 * vAxis.y + z0 * vAxis.z);
						float u1 = (float) (x1 * uAxis.x + y1 * uAxis.y + z1 * uAxis.z);
						float v1 = (float) (x1 * vAxis.x + y1 * vAxis.y + z1 * vAxis.z);
						float u2 = (float) (x2 * uAxis.x + y2 * uAxis.y + z2 * uAxis.z);
						float v2 = (float) (x2 * vAxis.x + y2 * vAxis.y + z2 * vAxis.z);
						float triMinU = Math.min(u0, Math.min(u1, u2));
						float triMaxU = Math.max(u0, Math.max(u1, u2));
						float triMinV = Math.min(v0, Math.min(v1, v2));
						float triMaxV = Math.max(v0, Math.max(v1, v2));

						for(Blob blob : blobs) {
							if(triMaxU < blob.minU || triMinU > blob.maxU || triMaxV < blob.minV || triMinV > blob.maxV) continue;
							clipAndEmit(buffer, ax, ay, az, au, av, bx, by, bz, bu, bv,
									x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2,
									nx, ny, nz, blob, uOffset, vOffset);
						}
					}
				}
			}
		}

		tessellator.draw();
		GL11.glEndList();
		return list;
	}

	private static void clipAndEmit(BufferBuilder buffer,
			float[] ax, float[] ay, float[] az, float[] au, float[] av,
			float[] bx, float[] by, float[] bz, float[] bu, float[] bv,
			float x0, float y0, float z0, float u0, float v0,
			float x1, float y1, float z1, float u1, float v1,
			float x2, float y2, float z2, float u2, float v2,
			float nx, float ny, float nz, Blob blob, float uOffset, float vOffset) {

		ax[0] = x0; ay[0] = y0; az[0] = z0; au[0] = u0; av[0] = v0;
		ax[1] = x1; ay[1] = y1; az[1] = z1; au[1] = u1; av[1] = v1;
		ax[2] = x2; ay[2] = y2; az[2] = z2; au[2] = u2; av[2] = v2;

		float[] sx = ax, sy = ay, sz = az, su = au, sv = av;
		float[] dx = bx, dy = by, dz = bz, du = bu, dv = bv;
		int count = 3;

		int edges = blob.px.length;
		for(int edge = 0; edge < edges && count >= 3; edge++) {
			int next = (edge + 1) % edges;
			float e0u = blob.px[edge];
			float e0v = blob.pz[edge];
			float ex = blob.px[next] - e0u;
			float ez = blob.pz[next] - e0v;

			int out = 0;
			for(int i = 0; i < count; i++) {
				int j = (i + 1) % count;
				float da = ex * (sv[i] - e0v) - ez * (su[i] - e0u);
				float db = ex * (sv[j] - e0v) - ez * (su[j] - e0u);

				if(da >= 0F) {
					dx[out] = sx[i]; dy[out] = sy[i]; dz[out] = sz[i]; du[out] = su[i]; dv[out] = sv[i];
					out++;
				}
				if((da < 0F && db > 0F) || (da > 0F && db < 0F)) {
					float t = da / (da - db);
					dx[out] = sx[i] + (sx[j] - sx[i]) * t;
					dy[out] = sy[i] + (sy[j] - sy[i]) * t;
					dz[out] = sz[i] + (sz[j] - sz[i]) * t;
					du[out] = su[i] + (su[j] - su[i]) * t;
					dv[out] = sv[i] + (sv[j] - sv[i]) * t;
					out++;
				}
			}

			count = out;
			float[] tmp;
			tmp = sx; sx = dx; dx = tmp;
			tmp = sy; sy = dy; dy = tmp;
			tmp = sz; sz = dz; dz = tmp;
			tmp = su; su = du; du = tmp;
			tmp = sv; sv = dv; dv = tmp;
		}

		if(count < 3) return;

		for(int i = 1; i < count - 1; i++) {
			emitVertex(buffer, sx[0], sy[0], sz[0], su[0], sv[0], nx, ny, nz, uOffset, vOffset);
			emitVertex(buffer, sx[i], sy[i], sz[i], su[i], sv[i], nx, ny, nz, uOffset, vOffset);
			emitVertex(buffer, sx[i + 1], sy[i + 1], sz[i + 1], su[i + 1], sv[i + 1], nx, ny, nz, uOffset, vOffset);
		}
	}

	private static void emitVertex(BufferBuilder buffer, float x, float y, float z, float u, float v,
			float nx, float ny, float nz, float uOffset, float vOffset) {
		buffer.pos(x, y, z).tex(u / FLUID_TILE + uOffset, v / FLUID_TILE + vOffset).normal(nx, ny, nz).endVertex();
	}
}
