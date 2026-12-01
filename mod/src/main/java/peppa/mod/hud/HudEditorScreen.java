package peppa.mod.hud;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;

import java.io.IOException;

/**
 * Editor do HUD (Shift direito): arraste cada item para onde quiser; os botões no meio ligam e desligam.
 * Fechar (Esc ou "Pronto") salva.
 */
public final class HudEditorScreen extends GuiScreen {
    private final HudManager hud;
    private HudModule dragging;
    private int dragDX;
    private int dragDY;

    public HudEditorScreen(HudManager hud) {
        this.hud = hud;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        int n = hud.modules.size();
        int bw = 120;
        int bh = 20;
        int top = height / 2 - (n * (bh + 2)) / 2 - 10;
        for (int i = 0; i < n; i++) {
            buttonList.add(new GuiButton(i, width / 2 - bw / 2, top + i * (bh + 2), bw, bh, label(hud.modules.get(i))));
        }
        buttonList.add(new GuiButton(1000, width / 2 - bw / 2, top + n * (bh + 2) + 6, bw, bh, "Pronto"));
    }

    private static String label(HudModule m) {
        return m.name + ": " + (m.enabled() ? "§aligado" : "§cdesligado");
    }

    @Override
    protected void actionPerformed(GuiButton b) throws IOException {
        if (b.id == 1000) {
            mc.displayGuiScreen(null);
            return;
        }
        HudModule m = hud.modules.get(b.id);
        m.cfg.enabled = !m.cfg.enabled;
        b.displayString = label(m);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, width, height, 0x80100818);
        ScaledResolution res = new ScaledResolution(mc);
        hud.renderAll(res, true);
        // contorno roxo em volta de cada item, para mostrar que dá para arrastar
        for (HudModule m : hud.modules) {
            if (!m.enabled()) continue;
            int[] p = hud.position(m, res);
            int c = m == dragging ? HudModule.RED : HudModule.PURPLE;
            drawRect(p[0] - 1, p[1] - 1, p[0] + m.width() + 1, p[1], c);
            drawRect(p[0] - 1, p[1] + m.height(), p[0] + m.width() + 1, p[1] + m.height() + 1, c);
            drawRect(p[0] - 1, p[1], p[0], p[1] + m.height(), c);
            drawRect(p[0] + m.width(), p[1], p[0] + m.width() + 1, p[1] + m.height(), c);
        }
        drawCenteredString(fontRendererObj, "§lPeppa Client §r- HUD", width / 2, 12, 0xFFFF1654);
        drawCenteredString(fontRendererObj, "Arraste os itens. Os botões ligam e desligam.", width / 2, 24, 0xFFC9B8E0);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        super.mouseClicked(mouseX, mouseY, button);
        if (button != 0) return;
        for (GuiButton b : buttonList) if (b.isMouseOver()) return; // clicou num botão
        ScaledResolution res = new ScaledResolution(mc);
        for (int i = hud.modules.size() - 1; i >= 0; i--) {
            HudModule m = hud.modules.get(i);
            if (!m.enabled()) continue;
            int[] p = hud.position(m, res);
            if (mouseX >= p[0] && mouseX <= p[0] + m.width() && mouseY >= p[1] && mouseY <= p[1] + m.height()) {
                dragging = m;
                dragDX = mouseX - p[0];
                dragDY = mouseY - p[1];
                return;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        if (dragging == null) return;
        ScaledResolution res = new ScaledResolution(mc);
        int x = Math.max(0, Math.min(mouseX - dragDX, res.getScaledWidth() - dragging.width()));
        int y = Math.max(0, Math.min(mouseY - dragDY, res.getScaledHeight() - dragging.height()));
        hud.moveTo(dragging, x, y, res);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        dragging = null;
    }

    @Override
    public void onGuiClosed() {
        hud.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
