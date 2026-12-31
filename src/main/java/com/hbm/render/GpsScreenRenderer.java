package com.hbm.render;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

import org.lwjgl.opengl.GL11;

import com.hbm.lib.RefStrings;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemOilDetector;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.ThreadDownloadImageData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.IResource;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Dynamic 384x256 pixel display drawn over the detector model's recessed screen.
 */
@SideOnly(Side.CLIENT)
public class GpsScreenRenderer {

	public static final int WIDTH = 384;
	public static final int HEIGHT = 256;
	public static final float BLOCKS_PER_PIXEL = 0.25F;

	private static final int KIND_OIL = 0;
	private static final int KIND_OIL_SAND = 1;
	private static final int KIND_BEDROCK = 2;
	private static final int KIND_SHALE_GAS = 3;
	private static final int FILTER_ALL = 0;
	private static final int FILTER_OIL = 1;
	private static final int FILTER_GAS = 2;
	private static final int FILTER_BEDROCK = 3;

	private static final int COLOR_BG = 0xFF000000;
	private static final int COLOR_GRID = 0xFF202020;
	private static final int COLOR_COMPASS = 0xFFFFFFFF;
	private static final int COLOR_FALLBACK_OIL = 0xFFD17A22;
	private static final int COLOR_FALLBACK_BEDROCK = 0xFF9E1B12;
	private static final int COLOR_FALLBACK_GAS_SHALE = 0xFF7A8A78;
	private static final int COLOR_FALLBACK_PLAYER = 0xFF35FF45;
	private static final int COMPASS_MARGIN_X = 20;
	private static final int COMPASS_MARGIN_Y = 20;
	private static final int COMPASS_SCALE = 4;
	private static final int SKIN_FACE_SIZE = 8;
	private static final int FACE_SIZE = 20;

	private static final float SCREEN_X1 = -0.32F;
	private static final float SCREEN_X2 = 0.06F;
	private static final float SCREEN_Y1 = -0.197F;
	private static final float SCREEN_Y2 = 0.057F;
	private static final float SCREEN_Z = 0.096F;

	private static final ResourceLocation ORE_OIL_TEX = new ResourceLocation(RefStrings.MODID, "textures/blocks/ore_oil.png");
	private static final ResourceLocation ORE_OIL_SAND_TEX = new ResourceLocation(RefStrings.MODID, "textures/blocks/ore_oil_sand.png");
	private static final ResourceLocation ORE_BEDROCK_OIL_TEX = new ResourceLocation(RefStrings.MODID, "textures/blocks/ore_bedrock_oil.png");
	private static final ResourceLocation ORE_GNEISS_GAS_TEX = new ResourceLocation(RefStrings.MODID, "textures/blocks/ore_gneiss_gas.png");

	private static DynamicTexture texture;
	private static ResourceLocation location;
	private static int[] pixels;
	private static List<Marker> markers = new ArrayList<Marker>();
	private static int activeFilter = FILTER_ALL;
	private static long markerExpireNanos = 0L;
	private static long refreshStartNanos = 0L;
	private static final long REFRESH_HIDE_NANOS = 150_000_000L;
	private static final long REFRESH_SPREAD_NANOS = 350_000_000L;
	private static final long REFRESH_TOTAL_NANOS = REFRESH_HIDE_NANOS + REFRESH_SPREAD_NANOS;
	private static final long DISAPPEAR_SPREAD_NANOS = 400_000_000L;
	private static final double SPREAD_DISTANCE = 80.0D;

	private static final TextureIcon[] MARKER_ICONS = new TextureIcon[4];
	private static boolean iconsLoaded = false;
	private static ResourceLocation cachedSkinLocation;
	private static int[] cachedSkinFace;
	private static boolean skinFaceReady = false;
	private static long skinRetryTick = -1L;
	private static Field skinImageField;

	private static final String[] GLYPH_N = {"#..#", "##.#", "#.##", "#..#", "#..#"};
	private static final String[] GLYPH_E = {"###", "#..", "###", "#..", "###"};
	private static final String[] GLYPH_S = {"###", "#..", "###", "..#", "###"};
	private static final String[] GLYPH_W = {"#...#", "#...#", "#.#.#", "#.#.#", ".#.#."};
	private static final String[] GLYPH_CYR_S = {"###", "#..", "#..", "#..", "###"};
	private static final String[] GLYPH_CYR_V = {"##.", "#.#", "##.", "#.#", "##."};
	private static final String[] GLYPH_CYR_YU = {"#.###", "#.#.#", "###.#", "#.#.#", "#.###"};
	private static final String[] GLYPH_LAT_A = {".#.", "#.#", "###", "#.#", "#.#"};
	private static final String[] GLYPH_LAT_L = {"#..", "#..", "#..", "#..", "###"};
	private static final String[] GLYPH_LAT_O = {"###", "#.#", "#.#", "#.#", "###"};
	private static final String[] GLYPH_LAT_I = {"###", ".#.", ".#.", ".#.", "###"};
	private static final String[] GLYPH_LAT_G = {"###", "#..", "#.#", "#.#", "###"};
	private static final String[] GLYPH_LAT_S = {"###", "#..", "###", "..#", "###"};
	private static final String[] GLYPH_LAT_B = {"##.", "#.#", "##.", "#.#", "##."};
	private static final String[] GLYPH_LAT_E = {"###", "#..", "##.", "#..", "###"};
	private static final String[] GLYPH_LAT_D = {"##.", "#.#", "#.#", "#.#", "##."};
	private static final String[] GLYPH_LAT_R = {"##.", "#.#", "##.", "#.#", "#.#"};
	private static final String[] GLYPH_LAT_C = {"###", "#..", "#..", "#..", "###"};
	private static final String[] GLYPH_LAT_K = {"#.#", "#.#", "##.", "#.#", "#.#"};
	private static final String[] GLYPH_CYR_B = {"###", "#..", "###", "#.#", "###"};
	private static final String[] GLYPH_CYR_E = {"###", "#..", "##.", "#..", "###"};
	private static final String[] GLYPH_CYR_N = {"#.#", "#.#", "###", "#.#", "#.#"};
	private static final String[] GLYPH_CYR_F = {".#.", "###", "#.#", "###", ".#."};
	private static final String[] GLYPH_CYR_T = {"###", ".#.", ".#.", ".#.", ".#."};
	private static final String[] GLYPH_CYR_SOFT = {"#..", "#..", "##.", "#.#", "##."};
	private static final String[] GLYPH_CYR_G = {"###", "#..", "#..", "#..", "#.."};
	private static final String[] GLYPH_CYR_Z = {"###", "..#", "###", "..#", "###"};
	private static final String[] GLYPH_DOT = {"...", "...", "...", "...", ".#."};

	private static final class Marker {
		final int x;
		final int z;
		final int kind;
		final int size;

		Marker(int x, int z, int kind, int size) {
			this.x = x;
			this.z = z;
			this.kind = kind;
			this.size = size;
		}
	}

	private static final class TextureIcon {
		final int[] pixels;
		final int width;
		final int height;

		TextureIcon(BufferedImage image) {
			this.width = image.getWidth();
			this.height = image.getHeight();
			this.pixels = new int[width * height];
			image.getRGB(0, 0, width, height, pixels, 0, width);
		}
	}

	public static void triggerRefresh() {
		refreshStartNanos = System.nanoTime();
	}

	public static void setMarkers(int[] xs, int[] zs, byte[] types, byte[] sizes, int filter, int ttlTicks) {
		List<Marker> updated = new ArrayList<Marker>();
		if(ttlTicks > 0 && xs != null && zs != null && types != null) {
			int count = Math.min(xs.length, Math.min(zs.length, types.length));
			for(int i = 0; i < count; i++) {
				int size = sizes != null && i < sizes.length ? sizes[i] : 32;
				updated.add(new Marker(xs[i], zs[i], types[i] & 0xFF, Math.max(1, size)));
			}
			markerExpireNanos = System.nanoTime() + ttlTicks * 50_000_000L;
		} else {
			markerExpireNanos = 0L;
		}
		markers = updated;
		activeFilter = filter >= FILTER_ALL && filter <= FILTER_BEDROCK ? filter : FILTER_ALL;
	}

	private static boolean matchesFilter(int kind, int filter) {
		switch(filter) {
		case FILTER_OIL: return kind == KIND_OIL || kind == KIND_OIL_SAND;
		case FILTER_GAS: return kind == KIND_SHALE_GAS;
		case FILTER_BEDROCK: return kind == KIND_BEDROCK;
		default: return true;
		}
	}

	private static void ensureTexture() {
		if(texture == null) {
			texture = new DynamicTexture(WIDTH, HEIGHT);
			pixels = texture.getTextureData();
			location = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("hbm_gps_screen", texture);
		}
		if(!iconsLoaded) {
			iconsLoaded = true;
			MARKER_ICONS[KIND_OIL] = loadBlockIcon(ORE_OIL_TEX);
			MARKER_ICONS[KIND_OIL_SAND] = loadBlockIcon(ORE_OIL_SAND_TEX);
			MARKER_ICONS[KIND_BEDROCK] = loadBlockIcon(ORE_BEDROCK_OIL_TEX);
			MARKER_ICONS[KIND_SHALE_GAS] = loadBlockIcon(ORE_GNEISS_GAS_TEX);
		}
	}

	private static TextureIcon loadBlockIcon(ResourceLocation resourceLocation) {
		BufferedImage image = loadResourceImage(resourceLocation);
		return image == null ? null : new TextureIcon(image);
	}

	private static BufferedImage loadResourceImage(ResourceLocation resourceLocation) {
		try {
			IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(resourceLocation);
			try(InputStream input = resource.getInputStream()) {
				return ImageIO.read(input);
			}
		} catch(Exception e) {
			return null;
		}
	}

	private static BufferedImage loadSkinImage(ResourceLocation resourceLocation) {
		BufferedImage resourceImage = loadResourceImage(resourceLocation);
		if(resourceImage != null) return resourceImage;

		try {
			ITextureObject textureObject = Minecraft.getMinecraft().getTextureManager().getTexture(resourceLocation);
			if(textureObject instanceof ThreadDownloadImageData) {
				if(skinImageField == null) {
					skinImageField = ReflectionHelper.findField(ThreadDownloadImageData.class, "bufferedImage", "field_110560_d");
				}
				return (BufferedImage) skinImageField.get(textureObject);
			}
		} catch(Exception e) {
			// Skin not ready yet or unavailable; fall back to the default skin.
		}
		return null;
	}

	private static int[] extractFace(BufferedImage skin) {
		if(skin == null || skin.getWidth() < 16 || skin.getHeight() < 16) return null;
		int[] face = new int[SKIN_FACE_SIZE * SKIN_FACE_SIZE];
		boolean hasHatLayer = skin.getWidth() >= 64 && skin.getHeight() >= 64;
		for(int y = 0; y < SKIN_FACE_SIZE; y++) {
			for(int x = 0; x < SKIN_FACE_SIZE; x++) {
				int base = skin.getRGB(8 + x, 8 + y) | 0xFF000000;
				if(hasHatLayer) {
					int hat = skin.getRGB(40 + x, 8 + y);
					base = blendArgb(base, hat);
				}
				face[y * SKIN_FACE_SIZE + x] = base;
			}
		}
		return face;
	}

	private static int[] getPlayerFace(EntityPlayer player) {
		ResourceLocation skinLocation = DefaultPlayerSkin.getDefaultSkin(player.getUniqueID());
		if(player instanceof AbstractClientPlayer) {
			ResourceLocation playerSkin = ((AbstractClientPlayer) player).getLocationSkin();
			if(playerSkin != null) skinLocation = playerSkin;
		}

		long now = player.world == null ? 0L : player.world.getTotalWorldTime();
		if(skinFaceReady && skinLocation.equals(cachedSkinLocation) && cachedSkinFace != null) {
			return cachedSkinFace;
		}
		if(!skinFaceReady && cachedSkinFace != null && now < skinRetryTick) {
			return cachedSkinFace;
		}

		BufferedImage image = loadSkinImage(skinLocation);
		boolean exactSkin = image != null;
		if(image == null) {
			image = loadSkinImage(DefaultPlayerSkin.getDefaultSkin(player.getUniqueID()));
		}

		if(image != null) {
			int[] face = extractFace(image);
			if(face != null) {
				cachedSkinFace = face;
				cachedSkinLocation = skinLocation;
				skinFaceReady = exactSkin;
				skinRetryTick = exactSkin ? 0L : now + 20L;
				return cachedSkinFace;
			}
		}

		if(cachedSkinFace == null) {
			cachedSkinFace = new int[SKIN_FACE_SIZE * SKIN_FACE_SIZE];
			Arrays.fill(cachedSkinFace, COLOR_FALLBACK_PLAYER);
		}
		cachedSkinLocation = skinLocation;
		skinFaceReady = false;
		skinRetryTick = now + 20L;
		return cachedSkinFace;
	}

	private static int blendArgb(int dst, int src) {
		int sa = (src >>> 24) & 255;
		if(sa == 0) return dst;
		if(sa == 255) return src | 0xFF000000;
		int da = (dst >>> 24) & 255;
		int outA = sa + da * (255 - sa) / 255;
		if(outA == 0) return 0;

		int sr = (src >> 16) & 255, sg = (src >> 8) & 255, sb = src & 255;
		int dr = (dst >> 16) & 255, dg = (dst >> 8) & 255, db = dst & 255;
		int outR = (sr * sa + dr * da * (255 - sa) / 255) / outA;
		int outG = (sg * sa + dg * da * (255 - sa) / 255) / outA;
		int outB = (sb * sa + db * da * (255 - sa) / 255) / outA;
		return (outA << 24) | (outR << 16) | (outG << 8) | outB;
	}

	private static void putPixel(int x, int y, int color) {
		if(x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) return;
		int index = y * WIDTH + x;
		pixels[index] = blendArgb(pixels[index], color);
	}

	private static void fillSquare(int centerX, int centerY, int size, int color) {
		int startX = centerX - size / 2;
		int startY = centerY - size / 2;
		for(int y = startY; y < startY + size; y++) {
			if(y < 0 || y >= HEIGHT) continue;
			for(int x = startX; x < startX + size; x++) {
				if(x < 0 || x >= WIDTH) continue;
				pixels[y * WIDTH + x] = color;
			}
		}
	}

	private static void drawIcon(int kind, int centerX, int centerY, int size) {
		TextureIcon icon = kind >= 0 && kind < MARKER_ICONS.length ? MARKER_ICONS[kind] : null;
		if(icon == null) {
			fillSquare(centerX, centerY, size, fallbackColor(kind));
			return;
		}

		int startX = centerX - size / 2;
		int startY = centerY - size / 2;
		for(int py = 0; py < size; py++) {
			int outY = startY + py;
			if(outY < 0 || outY >= HEIGHT) continue;
			int sy = Math.min(icon.height - 1, (py * icon.height) / size);
			for(int px = 0; px < size; px++) {
				int outX = startX + px;
				if(outX < 0 || outX >= WIDTH) continue;
				int sx = Math.min(icon.width - 1, (px * icon.width) / size);
				putPixel(outX, outY, icon.pixels[sy * icon.width + sx]);
			}
		}
	}

	private static int fallbackColor(int kind) {
		switch(kind) {
		case KIND_BEDROCK: return COLOR_FALLBACK_BEDROCK;
		case KIND_SHALE_GAS: return COLOR_FALLBACK_GAS_SHALE;
		default: return COLOR_FALLBACK_OIL;
		}
	}

	private static void drawFace(EntityPlayer player, int centerX, int centerY) {
		int[] face = getPlayerFace(player);
		if(face == null) return;
		int startX = centerX - FACE_SIZE / 2;
		int startY = centerY - FACE_SIZE / 2;
		for(int y = 0; y < FACE_SIZE; y++) {
			int skinY = Math.min(SKIN_FACE_SIZE - 1, y * SKIN_FACE_SIZE / FACE_SIZE);
			for(int x = 0; x < FACE_SIZE; x++) {
				int skinX = Math.min(SKIN_FACE_SIZE - 1, x * SKIN_FACE_SIZE / FACE_SIZE);
				putPixel(startX + x, startY + y, face[skinY * SKIN_FACE_SIZE + skinX]);
			}
		}
	}

	private static void drawGlyph(String[] glyph, int centerX, int centerY, int color) {
		if(glyph == null) return;
		int height = glyph.length * COMPASS_SCALE;
		int width = 0;
		for(String row : glyph) width = Math.max(width, row.length() * COMPASS_SCALE);
		int startX = centerX - width / 2;
		int startY = centerY - height / 2;
		for(int y = 0; y < glyph.length; y++) {
			String row = glyph[y];
			for(int x = 0; x < row.length(); x++) {
				if(row.charAt(x) != '#') continue;
				for(int sy = 0; sy < COMPASS_SCALE; sy++) {
					for(int sx = 0; sx < COMPASS_SCALE; sx++) {
						int px = startX + x * COMPASS_SCALE + sx;
						int py = startY + y * COMPASS_SCALE + sy;
						if(px >= 0 && px < WIDTH && py >= 0 && py < HEIGHT) {
							pixels[py * WIDTH + px] = color;
						}
					}
				}
			}
		}
	}

	private static void drawCompass(double yawCos, double yawSin, int centerX, int centerY) {
		String language = Minecraft.getMinecraft().gameSettings.language;
		boolean russian = language != null && language.toLowerCase(Locale.ROOT).startsWith("ru");
		String[] north = russian ? GLYPH_CYR_S : GLYPH_N;
		String[] east = russian ? GLYPH_CYR_V : GLYPH_E;
		String[] south = russian ? GLYPH_CYR_YU : GLYPH_S;
		String[] west = russian ? GLYPH_CYR_Z : GLYPH_W;

		double radiusX = WIDTH / 2.0D - COMPASS_MARGIN_X;
		double radiusY = HEIGHT / 2.0D - COMPASS_MARGIN_Y;

		drawCompassDirection(north, 0.0D, -1.0D, yawCos, yawSin, centerX, centerY, radiusX, radiusY);
		drawCompassDirection(east, 1.0D, 0.0D, yawCos, yawSin, centerX, centerY, radiusX, radiusY);
		drawCompassDirection(south, 0.0D, 1.0D, yawCos, yawSin, centerX, centerY, radiusX, radiusY);
		drawCompassDirection(west, -1.0D, 0.0D, yawCos, yawSin, centerX, centerY, radiusX, radiusY);
	}

	private static void drawCompassDirection(String[] glyph, double dx, double dz,
			double yawCos, double yawSin, int centerX, int centerY, double radiusX, double radiusY) {
		double right = -dx * yawCos - dz * yawSin;
		double forward = -dx * yawSin + dz * yawCos;
		int x = centerX + (int) Math.round(right * radiusX);
		int y = centerY - (int) Math.round(forward * radiusY);
		drawGlyph(glyph, x, y, COLOR_COMPASS);
	}

	private static String[] glyphFor(char c) {
		switch(c) {
		case 'A': return GLYPH_LAT_A;
		case 'L': return GLYPH_LAT_L;
		case 'O': return GLYPH_LAT_O;
		case 'I': return GLYPH_LAT_I;
		case 'G': return GLYPH_LAT_G;
		case 'S': return GLYPH_LAT_S;
		case 'B': return GLYPH_LAT_B;
		case 'E': return GLYPH_LAT_E;
		case 'D': return GLYPH_LAT_D;
		case 'R': return GLYPH_LAT_R;
		case 'C': return GLYPH_LAT_C;
		case 'K': return GLYPH_LAT_K;
		case '\u0410': return GLYPH_LAT_A;
		case '\u0411': return GLYPH_CYR_B;
		case '\u0412': return GLYPH_CYR_V;
		case '\u0421': return GLYPH_CYR_S;
		case '\u0415': return GLYPH_CYR_E;
		case '\u041D': return GLYPH_CYR_N;
		case '\u0424': return GLYPH_CYR_F;
		case '\u0422': return GLYPH_CYR_T;
		case '\u042C': return GLYPH_CYR_SOFT;
		case '\u0413': return GLYPH_CYR_G;
		case '\u0417': return GLYPH_CYR_Z;
		case '.': return GLYPH_DOT;
		default: return null;
		}
	}

	private static void drawText(String text, int x, int y, int color, int scale) {
		int cursorX = x;
		for(int i = 0; i < text.length(); i++) {
			String[] glyph = glyphFor(text.charAt(i));
			if(glyph == null) continue;
			int width = 0;
			for(String row : glyph) width = Math.max(width, row.length());
			for(int gy = 0; gy < glyph.length; gy++) {
				String row = glyph[gy];
				for(int gx = 0; gx < row.length(); gx++) {
					if(row.charAt(gx) != '#') continue;
					for(int sy = 0; sy < scale; sy++) {
						for(int sx = 0; sx < scale; sx++) {
							int px = cursorX + gx * scale + sx;
							int py = y + gy * scale + sy;
							if(px >= 0 && px < WIDTH && py >= 0 && py < HEIGHT) {
								pixels[py * WIDTH + px] = color;
							}
						}
					}
				}
			}
			cursorX += (width + 1) * scale;
		}
	}

	private static String filterLabel(int filter, boolean russian) {
		switch(filter) {
		case FILTER_OIL: return russian ? "\u041D\u0415\u0424\u0422\u042C" : "OIL";
		case FILTER_GAS: return russian ? "\u0413\u0410\u0417" : "GAS";
		case FILTER_BEDROCK: return russian ? "\u0411.\u041D\u0415\u0424\u0422\u042C" : "BEDROCK";
		default: return russian ? "\u0412\u0421\u0415" : "ALL";
		}
	}

	private static void drawClippedLine(double x0, double y0, double x1, double y1, int color) {
		double dx = x1 - x0;
		double dy = y1 - y0;
		double tMin = 0.0D;
		double tMax = 1.0D;
		double[] p = { -dx, dx, -dy, dy };
		double[] q = { x0, (WIDTH - 1) - x0, y0, (HEIGHT - 1) - y0 };
		for(int i = 0; i < 4; i++) {
			if(p[i] == 0.0D) {
				if(q[i] < 0.0D) return;
			} else {
				double t = q[i] / p[i];
				if(p[i] < 0.0D) {
					if(t > tMax) return;
					if(t > tMin) tMin = t;
				} else {
					if(t < tMin) return;
					if(t < tMax) tMax = t;
				}
			}
		}

		int ix0 = (int) Math.round(x0 + dx * tMin);
		int iy0 = (int) Math.round(y0 + dy * tMin);
		int ix1 = (int) Math.round(x0 + dx * tMax);
		int iy1 = (int) Math.round(y0 + dy * tMax);
		drawLine(ix0, iy0, ix1, iy1, color);
	}

	private static void drawLine(int x0, int y0, int x1, int y1, int color) {
		int dx = Math.abs(x1 - x0);
		int sx = x0 < x1 ? 1 : -1;
		int dy = -Math.abs(y1 - y0);
		int sy = y0 < y1 ? 1 : -1;
		int err = dx + dy;

		while(true) {
			if(x0 >= 0 && x0 < WIDTH && y0 >= 0 && y0 < HEIGHT) {
				pixels[y0 * WIDTH + x0] = color;
			}
			if(x0 == x1 && y0 == y1) break;
			int e2 = 2 * err;
			if(e2 >= dy) {
				err += dy;
				x0 += sx;
			}
			if(e2 <= dx) {
				err += dx;
				y0 += sy;
			}
		}
	}

	private static void drawChunkGrid(double px, double pz, double cos, double sin, int centerX, int centerY) {
		double range = 300.0D;
		int minGX = MathHelper.floor((px - range) / 16.0D) * 16;
		int maxGX = MathHelper.floor((px + range) / 16.0D) * 16 + 16;
		int minGZ = MathHelper.floor((pz - range) / 16.0D) * 16;
		int maxGZ = MathHelper.floor((pz + range) / 16.0D) * 16 + 16;

		// World lines parallel to Z (constant chunk X)
		for(int gx = minGX; gx <= maxGX; gx += 16) {
			double dx = gx - px;
			double dz0 = -range;
			double dz1 = range;
			double right0 = -dx * cos - dz0 * sin;
			double fwd0 = -dx * sin + dz0 * cos;
			double right1 = -dx * cos - dz1 * sin;
			double fwd1 = -dx * sin + dz1 * cos;
			drawClippedLine(centerX + right0 / BLOCKS_PER_PIXEL, centerY - fwd0 / BLOCKS_PER_PIXEL,
					centerX + right1 / BLOCKS_PER_PIXEL, centerY - fwd1 / BLOCKS_PER_PIXEL, COLOR_GRID);
		}

		// World lines parallel to X (constant chunk Z)
		for(int gz = minGZ; gz <= maxGZ; gz += 16) {
			double dz = gz - pz;
			double dx0 = -range;
			double dx1 = range;
			double right0 = -dx0 * cos - dz * sin;
			double fwd0 = -dx0 * sin + dz * cos;
			double right1 = -dx1 * cos - dz * sin;
			double fwd1 = -dx1 * sin + dz * cos;
			drawClippedLine(centerX + right0 / BLOCKS_PER_PIXEL, centerY - fwd0 / BLOCKS_PER_PIXEL,
					centerX + right1 / BLOCKS_PER_PIXEL, centerY - fwd1 / BLOCKS_PER_PIXEL, COLOR_GRID);
		}
	}

	private static void fillRect(int x, int y, int width, int height, int color) {
		int x1 = Math.max(0, x);
		int y1 = Math.max(0, y);
		int x2 = Math.min(WIDTH, x + width);
		int y2 = Math.min(HEIGHT, y + height);
		for(int py = y1; py < y2; py++) {
			int row = py * WIDTH;
			for(int px = x1; px < x2; px++) {
				pixels[row + px] = color;
			}
		}
	}

	private static void drawBatteryIcon(ItemStack stack) {
		double fraction = 1.0D;
		if(stack != null && stack.getItem() == ModItems.oil_detector) {
			fraction = (double) ((ItemOilDetector) stack.getItem()).getCharge(stack) / (double) ItemOilDetector.MAX_CHARGE;
		}
		fraction = MathHelper.clamp(fraction, 0.0D, 1.0D);
		boolean empty = fraction <= 0.0D;
		int borderColor = empty ? 0xFFFF0000 : 0xFFFFFFFF;
		int emptySegmentColor = empty ? 0xFF4A0000 : 0xFF303030;
		int[] segmentColors = new int[] { 0xFFFF0000, 0xFFFF4300, 0xFFFFF100, 0xFF93FF00 };
		int bars = empty ? 0 : Math.min(4, (int) Math.ceil(fraction * 4.0D));

		// Pixel-for-pixel copy of the attached reference: 10x5 body with 2px color bands + right cap.
		int unit = 4;
		int bodyCols = 10;
		int totalCols = 11;
		int rows = 5;
		int bx = WIDTH - 10 - totalCols * unit;
		int by = 8;

		for(int row = 0; row < rows; row++) {
			for(int col = 0; col < totalCols; col++) {
				int color;
				if(col == bodyCols) {
					// Right terminal cap, only on the middle three rows.
					if(row == 0 || row == rows - 1) continue;
					color = borderColor;
				} else if(row == 0 || row == rows - 1 || col == 0 || col == bodyCols - 1) {
					color = borderColor;
				} else {
					int segment = (col - 1) / 2;
					color = segment < bars ? segmentColors[segment] : emptySegmentColor;
				}
				fillRect(bx + col * unit, by + row * unit, unit, unit, color);
			}
		}
	}

	private static void updatePixels(EntityPlayer player, float partialTicks, ItemStack detectorStack) {
		Arrays.fill(pixels, COLOR_BG);

		double px = player.lastTickPosX + (player.posX - player.lastTickPosX) * partialTicks;
		double pz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partialTicks;
		float yaw = player.prevRotationYaw + MathHelper.wrapDegrees(player.rotationYaw - player.prevRotationYaw) * partialTicks;
		double rad = Math.toRadians(yaw);
		double cos = Math.cos(rad);
		double sin = Math.sin(rad);
		int centerX = WIDTH / 2;
		int centerY = HEIGHT / 2;
		drawChunkGrid(px, pz, cos, sin, centerX, centerY);

		long now = System.nanoTime();
		long refreshElapsed = refreshStartNanos == 0L ? Long.MAX_VALUE : now - refreshStartNanos;
		boolean refreshing = refreshElapsed >= 0L && refreshElapsed < REFRESH_TOTAL_NANOS;
		if(refreshStartNanos != 0L && refreshElapsed >= REFRESH_TOTAL_NANOS) refreshStartNanos = 0L;

		if(!markers.isEmpty() && markerExpireNanos != 0L && now >= markerExpireNanos) {
			markers = new ArrayList<Marker>();
			markerExpireNanos = 0L;
		}

		for(Marker marker : markers) {
			if(!matchesFilter(marker.kind, activeFilter)) continue;
			double dx = marker.x - px;
			double dz = marker.z - pz;
			double distance = Math.sqrt(dx * dx + dz * dz);
			float distanceFactor = (float) Math.min(1.0D, distance / SPREAD_DISTANCE);
			if(refreshing) {
				if(refreshElapsed < REFRESH_HIDE_NANOS) continue;
				long revealAt = REFRESH_HIDE_NANOS + (long) ((REFRESH_SPREAD_NANOS - 60_000_000L) * distanceFactor);
				if(refreshElapsed < revealAt) continue;
			}
			if(markerExpireNanos != 0L) {
				// Fade out far markers first and near markers last, ending at the ping expiry.
				long vanishAt = markerExpireNanos - (long) (DISAPPEAR_SPREAD_NANOS * distanceFactor);
				if(now >= vanishAt) continue;
			}
			// Rotate the map so the player's look direction is always up on the screen.
			double right = -dx * cos - dz * sin;
			double forward = -dx * sin + dz * cos;
			int mx = centerX + Math.round((float) (right / BLOCKS_PER_PIXEL));
			int my = centerY - Math.round((float) (forward / BLOCKS_PER_PIXEL));
			if(mx < -marker.size || my < -marker.size || mx >= WIDTH + marker.size || my >= HEIGHT + marker.size) continue;
			drawIcon(marker.kind, mx, my, marker.size);
		}

		drawFace(player, centerX, centerY);
		drawCompass(cos, sin, centerX, centerY);

		String language = Minecraft.getMinecraft().gameSettings.language;
		boolean russian = language != null && language.toLowerCase(Locale.ROOT).startsWith("ru");
		drawText(filterLabel(activeFilter, russian), 8, 8, COLOR_COMPASS, 4);
		drawBatteryIcon(detectorStack);
	}

	public static void render(EntityPlayer player, float partialTicks) {
		ensureTexture();
		ItemStack detector = player.getHeldItemMainhand();
		if(detector.getItem() != ModItems.oil_detector) {
			detector = player.getHeldItemOffhand();
		}
		updatePixels(player, partialTicks, detector);
		texture.updateDynamicTexture();

		Minecraft mc = Minecraft.getMinecraft();
		boolean wasCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		boolean wasLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
		float prevLx = OpenGlHelper.lastBrightnessX;
		float prevLy = OpenGlHelper.lastBrightnessY;
		GlStateManager.pushAttrib();
		try {
			GlStateManager.disableLighting();
			GlStateManager.disableCull();
			GlStateManager.enableTexture2D();
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			// The display is self-lit: force maximum lightmap so it stays readable in the dark.
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
			mc.getTextureManager().bindTexture(location);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);

			Tessellator tess = Tessellator.getInstance();
			BufferBuilder buf = tess.getBuffer();
			buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_LMAP_COLOR);
			buf.pos(SCREEN_X1, SCREEN_Y2, SCREEN_Z).tex(0.0D, 0.0D).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
			buf.pos(SCREEN_X1, SCREEN_Y1, SCREEN_Z).tex(0.0D, 1.0D).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
			buf.pos(SCREEN_X2, SCREEN_Y1, SCREEN_Z).tex(1.0D, 1.0D).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
			buf.pos(SCREEN_X2, SCREEN_Y2, SCREEN_Z).tex(1.0D, 0.0D).lightmap(240, 240).color(255, 255, 255, 255).endVertex();
			tess.draw();
		} finally {
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, prevLx, prevLy);
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			if(wasCull) GlStateManager.enableCull(); else GlStateManager.disableCull();
			if(wasLighting) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
			GlStateManager.popAttrib();
		}
	}
}
