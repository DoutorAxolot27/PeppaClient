package peppa.mod.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

/**
 * Um item do HUD. Cada um sabe o próprio tamanho e se desenha a partir do canto de cima à esquerda.
 * A posição fica guardada como fração da tela (ver {@link HudConfig.Entry}).
 */
public abstract class HudModule {
    /** Cores do Peppa Client. */
    public static final int RED = 0xFFFF1654;
    public static final int PURPLE = 0xFF7F47FF;
    public static final int BG = 0x90150A1E;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int MUTED = 0xFFC9B8E0;

    public final String id;
    public final String name;
    final HudConfig.Entry cfg;
    protected final Minecraft mc = Minecraft.getMinecraft();

    protected HudModule(HudConfig config, String id, String name, boolean on, float x, float y) {
        this.id = id;
        this.name = name;
        this.cfg = config.get(id, on, x, y);
    }

    public boolean enabled() {
        return cfg.enabled;
    }

    public abstract int width();

    public abstract int height();

    /** Desenha em (x, y). preview = está no editor (mostra mesmo sem dados, ex.: sem poções). */
    public abstract void render(int x, int y, boolean preview);

    /** Sem nada para mostrar agora (ex.: sem armadura): some fora do editor. */
    public boolean hasContent() {
        return true;
    }

    protected FontRenderer font() {
        return mc.fontRendererObj;
    }

    /** Caixa padrão: fundo escuro translúcido com uma barrinha vermelha do lado esquerdo. */
    protected static void box(int x, int y, int w, int h) {
        Gui.drawRect(x, y, x + w, y + h, BG);
        Gui.drawRect(x, y, x + 2, y + h, RED);
    }

    /** Caixa com uma linha de texto: "RÓTULO valor". */
    protected void labelBox(int x, int y, String label, String value) {
        box(x, y, width(), height());
        FontRenderer f = font();
        f.drawStringWithShadow(label, x + 6, y + 4, 0xFFFF6A90);
        f.drawStringWithShadow(value, x + 6 + f.getStringWidth(label) + 4, y + 4, TEXT);
    }

    protected int labelWidth(String label, String value) {
        return 6 + font().getStringWidth(label) + 4 + font().getStringWidth(value) + 6;
    }
}
