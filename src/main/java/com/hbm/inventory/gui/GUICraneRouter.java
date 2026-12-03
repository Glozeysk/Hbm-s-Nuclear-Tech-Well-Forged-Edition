package com.hbm.inventory.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import com.hbm.handler.threading.PacketThreading;
import com.hbm.inventory.container.ContainerCraneRouter;
import com.hbm.lib.RefStrings;
import com.hbm.packet.NBTControlPacket;
import com.hbm.tileentity.network.TileEntityCraneRouter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

public class GUICraneRouter extends GuiInfoContainer {

    private static final ResourceLocation texture =
            new ResourceLocation(RefStrings.MODID + ":textures/gui/storage/gui_crane_router.png");

    private final TileEntityCraneRouter router;
    private int selectedOutput = -1;

    private static final int TITLE_Y = 6;
    private static final int PANEL_TOP = 23;
    private static final int PANEL_BOTTOM = 101;
    private static final int PORT_PANEL_X = 6;
    private static final int PORT_PANEL_W = 74;
    private static final int RATIO_PANEL_X = 84;
    private static final int RATIO_PANEL_W = 86;
    private static final int ROW_START = 38;
    private static final int ROW_HEIGHT = 10;
    private static final int BAR_X = 96;
    private static final int BAR_W = 38;
    private static final int FRACTION_X = 138;

    /** Ports in the router's internal direction order: NORTH, UP, EAST, SOUTH, DOWN, WEST. */
    private static final int[][] PORT_POSITIONS = {
            {34, 38},
            {34, 56},
            {54, 56},
            {34, 74},
            {54, 74},
            {14, 56}
    };

    private static final String[] SIDE_LABELS = {"N", "U", "E", "S", "D", "W"};
    private static final String[] SIDE_NAMES = {"NORTH", "UP", "EAST", "SOUTH", "DOWN", "WEST"};

    /** Distinct colour for each side; inputs use this outline on both the GUI and the block. */
    private static final int[] SIDE_COLORS = {
            0xFF4FA3FF, // north - blue
            0xFF5FD35F, // up - green
            0xFFFF5A5A, // east - red
            0xFFFFD34F, // south - yellow
            0xFFB06CFF, // down - purple
            0xFF4FE0D0  // west - cyan
    };

    private static final int COLOR_OUTPUT = 0xFFFFA43A;
    private static final int COLOR_OFF = 0xFF707070;
    private static final int COLOR_TEXT = 0xFFFFFF;
    private static final int COLOR_TEXT_DIM = 0x4F4F4F;

    public GUICraneRouter(InventoryPlayer invPlayer, TileEntityCraneRouter router) {
        super(new ContainerCraneRouter(invPlayer, router));
        this.router = router;
        this.xSize = 176;
        this.ySize = 108;
    }

    private int getModeSafe(int index) {
        if(router == null || router.modes == null || index < 0 || index >= router.modes.length) {
            return TileEntityCraneRouter.MODE_NONE;
        }
        int mode = router.modes[index];
        return mode < 0 || mode > TileEntityCraneRouter.MODE_OUTPUT ? TileEntityCraneRouter.MODE_NONE : mode;
    }

    private int getWeightSafe(int index) {
        if(router == null || router.outputWeights == null || index < 0 || index >= router.outputWeights.length) {
            return 0;
        }
        return Math.max(0, Math.min(64, router.outputWeights[index]));
    }

    private List<Integer> getOutputs() {
        List<Integer> outputs = new ArrayList<>();
        for(int i = 0; i < 6; i++) {
            if(getModeSafe(i) == TileEntityCraneRouter.MODE_OUTPUT) {
                outputs.add(i);
            }
        }
        return outputs;
    }

    private int getTotalWeight() {
        int total = 0;
        for(int i = 0; i < 6; i++) {
            if(getModeSafe(i) == TileEntityCraneRouter.MODE_OUTPUT) {
                total += getWeightSafe(i);
            }
        }
        return total;
    }

    private int getPortX(int index) {
        return guiLeft + PORT_POSITIONS[index][0];
    }

    private int getPortY(int index) {
        return guiTop + PORT_POSITIONS[index][1];
    }

    private int getRowY(int row) {
        return guiTop + ROW_START + row * ROW_HEIGHT;
    }

    private boolean isHovered(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static int gcd(int a, int b) {
        while(b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.max(1, Math.abs(a));
    }

    private String getFraction(int weight, int total) {
        if(total <= 0) return "-";
        if(weight <= 0) return "0";
        int g = gcd(weight, total);
        return (weight / g) + "/" + (total / g);
    }

    private String getPercent(int weight, int total) {
        if(total <= 0) return "0%";
        return Math.round(100.0F * weight / total) + "%";
    }

    private int getSideColor(int index) {
        return index >= 0 && index < SIDE_COLORS.length ? SIDE_COLORS[index] : COLOR_OFF;
    }

    private static int brighten(int color, float amount) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        r += (int) ((255 - r) * amount);
        g += (int) ((255 - g) * amount);
        b += (int) ((255 - b) * amount);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private int getHighlightedOutput(int mouseX, int mouseY) {
        List<Integer> outputs = getOutputs();

        for(int row = 0; row < outputs.size(); row++) {
            int rowY = getRowY(row);
            if(isHovered(mouseX, mouseY, guiLeft + RATIO_PANEL_X + 2, rowY, RATIO_PANEL_W - 4, ROW_HEIGHT)) {
                return outputs.get(row);
            }
        }

        for(int i = 0; i < 6; i++) {
            if(getModeSafe(i) == TileEntityCraneRouter.MODE_OUTPUT && isHovered(mouseX, mouseY, getPortX(i), getPortY(i), 18, 18)) {
                return i;
            }
        }

        if(selectedOutput >= 0 && getModeSafe(selectedOutput) == TileEntityCraneRouter.MODE_OUTPUT) {
            return selectedOutput;
        }

        return -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        for(int i = 0; i < 6; i++) {
            if(isHovered(mouseX, mouseY, getPortX(i), getPortY(i), 18, 18)) {
                int current = getModeSafe(i);
                boolean manual = router.isManualOverride(i);
                int next;
                if(current == TileEntityCraneRouter.MODE_NONE) {
                    next = TileEntityCraneRouter.MODE_OUTPUT;
                } else if(current == TileEntityCraneRouter.MODE_OUTPUT) {
                    next = TileEntityCraneRouter.MODE_INPUT;
                } else if(!manual) {
                    next = TileEntityCraneRouter.MODE_INPUT; // lock auto input as manual
                } else {
                    next = TileEntityCraneRouter.MODE_NONE;
                }
                if(next == TileEntityCraneRouter.MODE_OUTPUT) {
                    selectedOutput = i;
                } else if(selectedOutput == i) {
                    selectedOutput = -1;
                }
                playClick();
                NBTTagCompound data = new NBTTagCompound();
                data.setInteger("toggle", i);
                PacketThreading.createSendToServerThreadedPacket(new NBTControlPacket(data, router.getPos()));
                return;
            }
        }

        boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        int step = shift ? 5 : 1;
        List<Integer> outputs = getOutputs();

        for(int row = 0; row < outputs.size(); row++) {
            int index = outputs.get(row);
            int rowY = getRowY(row);

            if(isHovered(mouseX, mouseY, guiLeft + RATIO_PANEL_X + 2, rowY, RATIO_PANEL_W - 4, ROW_HEIGHT)) {
                int delta = mouseButton == 1 ? -step : step;
                selectedOutput = index;
                playClick();
                NBTTagCompound data = new NBTTagCompound();
                data.setInteger("weightIndex", index);
                data.setInteger("weightDelta", delta);
                PacketThreading.createSendToServerThreadedPacket(new NBTControlPacket(data, router.getPos()));
                return;
            }
        }
    }

    private void playClick() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);

        for(int i = 0; i < 6; i++) {
            if(isHovered(mouseX, mouseY, getPortX(i), getPortY(i), 18, 18)) {
                int mode = getModeSafe(i);
                boolean manual = router.isManualOverride(i);
                String modeText = mode == TileEntityCraneRouter.MODE_INPUT ? (manual ? "INPUT (manual)" : "INPUT (auto)")
                        : mode == TileEntityCraneRouter.MODE_OUTPUT ? "OUTPUT" : "OFF";

                List<String> tooltip = new ArrayList<>();
                tooltip.add("§e" + SIDE_NAMES[i] + " §7- " + modeText);
                if(mode == TileEntityCraneRouter.MODE_INPUT) {
                    if(manual) {
                        tooltip.add("§7Click to disable this input");
                        tooltip.add("§8Manual input can point at any block");
                    } else {
                        tooltip.add("§7Click to lock as manual input");
                        tooltip.add("§8Auto-detected from a feeding conveyor");
                    }
                } else if(mode == TileEntityCraneRouter.MODE_OUTPUT) {
                    tooltip.add("§7Click to switch to input");
                    tooltip.add("§8Weight: §f" + getWeightSafe(i));
                } else {
                    tooltip.add("§7Click to enable as output");
                    tooltip.add("§8Cycle: OFF -> OUTPUT -> INPUT");
                }
                drawHoveringText(tooltip, mouseX, mouseY);
                return;
            }
        }

        List<Integer> outputs = getOutputs();
        int total = getTotalWeight();
        for(int row = 0; row < outputs.size(); row++) {
            int index = outputs.get(row);
            int rowY = getRowY(row);

            if(isHovered(mouseX, mouseY, guiLeft + RATIO_PANEL_X + 2, rowY, RATIO_PANEL_W - 4, ROW_HEIGHT)) {
                int weight = getWeightSafe(index);
                List<String> tooltip = new ArrayList<>();
                tooltip.add("§e" + SIDE_NAMES[index] + " §7output");
                tooltip.add("§7Priority: §f" + weight);
                tooltip.add("§7Share: §f" + getFraction(weight, total) + " §8(" + getPercent(weight, total) + ")");
                tooltip.add("");
                tooltip.add("§8Left click: +1");
                tooltip.add("§8Right click: -1");
                tooltip.add("§8Shift: +/-5");
                drawHoveringText(tooltip, mouseX, mouseY);
                return;
            }
        }

        super.renderHoveredToolTip(mouseX, mouseY);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String name = router.hasCustomInventoryName() ? router.getInventoryName() : I18n.format(router.getInventoryName());
        fontRenderer.drawString(name, xSize / 2 - fontRenderer.getStringWidth(name) / 2, TITLE_Y, 0x404040);

        fontRenderer.drawString("PORTS", PORT_PANEL_X + 2, PANEL_TOP + 2, COLOR_TEXT_DIM);
        fontRenderer.drawString("OUTPUT PRIORITY", RATIO_PANEL_X + 2, PANEL_TOP + 2, COLOR_TEXT_DIM);

        for(int i = 0; i < 6; i++) {
            int mode = getModeSafe(i);
            int color = mode == TileEntityCraneRouter.MODE_NONE ? COLOR_OFF
                    : brighten(getSideColor(i), mode == TileEntityCraneRouter.MODE_OUTPUT ? 0.35F : 0.15F);
            String label = SIDE_LABELS[i];
            int x = PORT_POSITIONS[i][0] + 9 - fontRenderer.getStringWidth(label) / 2;
            int y = PORT_POSITIONS[i][1] + 5;
            fontRenderer.drawStringWithShadow(label, x, y, color);
        }

        List<Integer> outputs = getOutputs();
        int total = getTotalWeight();

        if(outputs.isEmpty()) {
            fontRenderer.drawStringWithShadow("No outputs", RATIO_PANEL_X + 4, ROW_START + 2, COLOR_TEXT_DIM);
        } else {
            for(int row = 0; row < outputs.size(); row++) {
                int index = outputs.get(row);
                int rowY = ROW_START + row * ROW_HEIGHT;
                int weight = getWeightSafe(index);

                fontRenderer.drawStringWithShadow(SIDE_LABELS[index], RATIO_PANEL_X + 2, rowY + 1, getSideColor(index));
                fontRenderer.drawStringWithShadow(getFraction(weight, total), FRACTION_X, rowY + 1, 0x303030);
                fontRenderer.drawStringWithShadow("+", RATIO_PANEL_X + RATIO_PANEL_W - 8, rowY + 1, 0x707070);
            }
        }

    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        super.drawDefaultBackground();

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

        int highlight = getHighlightedOutput(mouseX, mouseY);

        // Port buttons
        for(int i = 0; i < 6; i++) {
            int mode = getModeSafe(i);
            int x = getPortX(i);
            int y = getPortY(i);
            int base = mode == TileEntityCraneRouter.MODE_NONE ? COLOR_OFF : getSideColor(i);
            float amount = i == highlight ? 0.7F : mode == TileEntityCraneRouter.MODE_OUTPUT ? 0.45F : 0.3F;
            int border = brighten(base, amount);
            int modeColor = mode == TileEntityCraneRouter.MODE_INPUT ? 0xFF4FA3FF
                    : mode == TileEntityCraneRouter.MODE_OUTPUT ? COLOR_OUTPUT : COLOR_OFF;

            drawRect(x, y, x + 18, y + 18, border);
            drawRect(x + 2, y + 2, x + 16, y + 16, 0xFF1A1A1A);
            drawRect(x + 2, y + 2, x + 16, y + 3, 0x55FFFFFF);
            drawRect(x + 13, y + 2, x + 16, y + 5, modeColor);
        }

        // Output priority rows and bars
        List<Integer> outputs = getOutputs();
        int total = getTotalWeight();
        for(int row = 0; row < outputs.size(); row++) {
            int index = outputs.get(row);
            int rowY = getRowY(row);
            int weight = getWeightSafe(index);
            int sideColor = getSideColor(index);
            boolean selected = index == highlight;

            if(selected) {
                int border = brighten(sideColor, 0.6F);
                drawRect(guiLeft + RATIO_PANEL_X + 2, rowY, guiLeft + RATIO_PANEL_X + RATIO_PANEL_W - 2, rowY + ROW_HEIGHT, border);
                drawRect(guiLeft + RATIO_PANEL_X + 3, rowY + 1, guiLeft + RATIO_PANEL_X + RATIO_PANEL_W - 3, rowY + ROW_HEIGHT - 1, 0xFF787770);
            } else {
                drawRect(guiLeft + RATIO_PANEL_X + 2, rowY, guiLeft + RATIO_PANEL_X + RATIO_PANEL_W - 2, rowY + ROW_HEIGHT, 0xFF787770);
            }

            drawRect(guiLeft + BAR_X - 1, rowY + 1, guiLeft + BAR_X + BAR_W + 1, rowY + 9, 0xFF4F4F4F);
            drawRect(guiLeft + BAR_X, rowY + 2, guiLeft + BAR_X + BAR_W, rowY + 8, 0xFF303030);

            int fill = total > 0 ? Math.round((float) BAR_W * weight / total) : 0;
            if(fill > 0) {
                int fillColor = selected ? brighten(sideColor, 0.25F) : sideColor;
                drawRect(guiLeft + BAR_X, rowY + 2, guiLeft + BAR_X + fill, rowY + 8, fillColor);
                drawRect(guiLeft + BAR_X, rowY + 2, guiLeft + BAR_X + fill, rowY + 3, 0x66FFFFFF);
            }
        }

        // Bright outer frame; follows the hovered/selected output's bar colour.
        int outer = highlight >= 0 ? brighten(getSideColor(highlight), 0.55F) : brighten(0xC7C1A3, 0.3F);
        int fx1 = guiLeft - 2;
        int fy1 = guiTop - 2;
        int fx2 = guiLeft + xSize + 2;
        int fy2 = guiTop + ySize + 2;
        int thickness = 2;
        drawRect(fx1, fy1, fx2, fy1 + thickness, outer);
        drawRect(fx1, fy2 - thickness, fx2, fy2, outer);
        drawRect(fx1, fy1 + thickness, fx1 + thickness, fy2 - thickness, outer);
        drawRect(fx2 - thickness, fy1 + thickness, fx2, fy2 - thickness, outer);
    }
}
