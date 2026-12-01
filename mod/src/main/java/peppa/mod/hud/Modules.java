package peppa.mod.hud;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Os itens do HUD. */
final class Modules {
    private Modules() {}

    static List<HudModule> all(HudConfig c, ClickCounter clicks) {
        List<HudModule> l = new ArrayList<HudModule>();
        l.add(new Fps(c));
        l.add(new Cps(c, clicks));
        l.add(new Ping(c));
        l.add(new Coords(c));
        l.add(new Armor(c));
        l.add(new Potions(c));
        l.add(new Keystrokes(c, clicks));
        return l;
    }

    static final class Fps extends HudModule {
        Fps(HudConfig c) {
            super(c, "fps", "FPS", true, 0.01f, 0.01f);
        }

        private String value() {
            return String.valueOf(net.minecraft.client.Minecraft.getDebugFPS());
        }

        @Override public int width() { return labelWidth("FPS", value()); }
        @Override public int height() { return 16; }
        @Override public void render(int x, int y, boolean preview) { labelBox(x, y, "FPS", value()); }
    }

    static final class Cps extends HudModule {
        private final ClickCounter clicks;

        Cps(HudConfig c, ClickCounter clicks) {
            super(c, "cps", "CPS", true, 0.01f, 0.085f);
            this.clicks = clicks;
        }

        private String value() {
            return clicks.left() + " | " + clicks.right();
        }

        @Override public int width() { return labelWidth("CPS", value()); }
        @Override public int height() { return 16; }
        @Override public void render(int x, int y, boolean preview) { labelBox(x, y, "CPS", value()); }
    }

    static final class Ping extends HudModule {
        Ping(HudConfig c) {
            super(c, "ping", "Ping", true, 0.01f, 0.16f);
        }

        private String value() {
            if (mc.thePlayer == null || mc.getNetHandler() == null) return "-";
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            if (info == null || mc.isSingleplayer()) return "-";
            return info.getResponseTime() + " ms";
        }

        @Override public int width() { return labelWidth("PING", value()); }
        @Override public int height() { return 16; }
        @Override public void render(int x, int y, boolean preview) { labelBox(x, y, "PING", value()); }
    }

    static final class Coords extends HudModule {
        private static final String[] DIRS = {"S", "SO", "O", "NO", "N", "NE", "L", "SE"};

        Coords(HudConfig c) {
            super(c, "coords", "Coordenadas", false, 0.01f, 0.235f);
        }

        private String value() {
            if (mc.thePlayer == null) return "0, 64, 0";
            int dir = MathHelper.floor_double(mc.thePlayer.rotationYaw * 8.0 / 360.0 + 0.5) & 7;
            return MathHelper.floor_double(mc.thePlayer.posX) + ", " + MathHelper.floor_double(mc.thePlayer.posY)
                    + ", " + MathHelper.floor_double(mc.thePlayer.posZ) + "  " + DIRS[dir];
        }

        @Override public int width() { return labelWidth("XYZ", value()); }
        @Override public int height() { return 16; }
        @Override public void render(int x, int y, boolean preview) { labelBox(x, y, "XYZ", value()); }
    }

    /** Armadura vestida (capacete em cima) com a durabilidade que falta. */
    static final class Armor extends HudModule {
        Armor(HudConfig c) {
            super(c, "armor", "Armadura", true, 0.90f, 0.70f);
        }

        @Override public int width() { return 58; }
        @Override public int height() { return 4 * 17 + 4; }

        @Override
        public boolean hasContent() {
            if (mc.thePlayer == null) return false;
            for (ItemStack s : mc.thePlayer.inventory.armorInventory) if (s != null) return true;
            return false;
        }

        @Override
        public void render(int x, int y, boolean preview) {
            box(x, y, width(), height());
            if (mc.thePlayer == null) return;
            FontRenderer f = font();
            ItemStack[] armor = mc.thePlayer.inventory.armorInventory;
            for (int i = 0; i < 4; i++) {
                ItemStack s = armor[3 - i]; // capacete primeiro
                int iy = y + 2 + i * 17;
                if (s == null) {
                    if (preview) f.drawStringWithShadow("-", x + 10, iy + 4, MUTED);
                    continue;
                }
                drawItem(s, x + 4, iy);
                if (s.isItemStackDamageable()) {
                    int left = s.getMaxDamage() - s.getItemDamage();
                    float pct = left / (float) s.getMaxDamage();
                    int color = pct > 0.5f ? 0xFF7CFF8A : pct > 0.2f ? 0xFFFFD25A : 0xFFFF4A6A;
                    f.drawStringWithShadow(String.valueOf(left), x + 23, iy + 4, color);
                }
            }
        }
    }

    /** Efeitos ativos com o tempo que falta. */
    static final class Potions extends HudModule {
        Potions(HudConfig c) {
            super(c, "potions", "Poções", true, 0.01f, 0.33f);
        }

        private Collection<PotionEffect> effects() {
            return mc.thePlayer == null ? new ArrayList<PotionEffect>() : mc.thePlayer.getActivePotionEffects();
        }

        @Override
        public boolean hasContent() {
            return !effects().isEmpty();
        }

        private String line(PotionEffect e) {
            String n = I18n.format(Potion.potionTypes[e.getPotionID()].getName());
            if (e.getAmplifier() > 0) n += " " + (e.getAmplifier() + 1);
            return n + "  " + Potion.getDurationString(e);
        }

        @Override
        public int width() {
            int w = font().getStringWidth("Velocidade 2  1:30");
            for (PotionEffect e : effects()) w = Math.max(w, font().getStringWidth(line(e)));
            return w + 21;
        }

        @Override
        public int height() {
            return Math.max(1, effects().size()) * 12 + 6;
        }

        @Override
        public void render(int x, int y, boolean preview) {
            box(x, y, width(), height());
            FontRenderer f = font();
            Collection<PotionEffect> list = effects();
            if (list.isEmpty()) {
                f.drawStringWithShadow("Poções", x + 6, y + 4, MUTED);
                return;
            }
            int i = 0;
            for (PotionEffect e : list) {
                // quadradinho na cor da poção + nome em branco (cores escuras ficavam ilegíveis)
                int color = Potion.potionTypes[e.getPotionID()].getLiquidColor() | 0xFF000000;
                int ly = y + 4 + i * 12;
                Gui.drawRect(x + 6, ly + 1, x + 12, ly + 7, color);
                f.drawStringWithShadow(line(e), x + 15, ly, TEXT);
                i++;
            }
        }
    }

    /** W A S D, botões do mouse (com CPS) e espaço; a tecla apertada acende em vermelho. */
    static final class Keystrokes extends HudModule {
        private static final int K = 22;
        private static final int G = 2;
        private final ClickCounter clicks;

        Keystrokes(HudConfig c, ClickCounter clicks) {
            super(c, "keystrokes", "Keystrokes", true, 0.88f, 0.02f);
            this.clicks = clicks;
        }

        @Override public int width() { return 3 * K + 2 * G; }
        @Override public int height() { return K * 3 + 10 + G * 3; }

        @Override
        public void render(int x, int y, boolean preview) {
            KeyBinding[] k = {mc.gameSettings.keyBindForward, mc.gameSettings.keyBindLeft,
                    mc.gameSettings.keyBindBack, mc.gameSettings.keyBindRight};
            key(x + K + G, y, K, K, "W", k[0].isKeyDown());
            key(x, y + K + G, K, K, "A", k[1].isKeyDown());
            key(x + K + G, y + K + G, K, K, "S", k[2].isKeyDown());
            key(x + 2 * (K + G), y + K + G, K, K, "D", k[3].isKeyDown());
            int half = (width() - G) / 2;
            int my = y + 2 * (K + G);
            key(x, my, half, K, "LMB " + clicks.left(), Mouse.isButtonDown(0));
            key(x + half + G, my, width() - half - G, K, "RMB " + clicks.right(), Mouse.isButtonDown(1));
            key(x, my + K + G, width(), 10, "", mc.gameSettings.keyBindJump.isKeyDown());
        }

        private void key(int x, int y, int w, int h, String text, boolean down) {
            Gui.drawRect(x, y, x + w, y + h, down ? 0xD0FF1654 : BG);
            if (text.isEmpty()) {
                Gui.drawRect(x + w / 4, y + h / 2, x + w * 3 / 4, y + h / 2 + 1, down ? TEXT : MUTED);
                return;
            }
            FontRenderer f = font();
            f.drawStringWithShadow(text, x + (w - f.getStringWidth(text)) / 2f, y + (h - 8) / 2f, TEXT);
        }
    }

    static void drawItem(ItemStack s, int x, int y) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        GlStateManager.pushMatrix();
        RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(s, x, y);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
    }
}
