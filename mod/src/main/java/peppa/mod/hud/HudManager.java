package peppa.mod.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.List;

/** Desenha o HUD por cima do jogo e conta os cliques. */
public final class HudManager {
    final HudConfig config;
    final List<HudModule> modules;
    private final ClickCounter clicks = new ClickCounter();

    public HudManager(HudConfig config) {
        this.config = config;
        this.modules = Modules.all(config, clicks);
        config.save(); // grava os padrões na primeira vez
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (event.buttonstate) clicks.click(event.button);
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.showDebugInfo || mc.gameSettings.hideGUI) return;
        if (mc.currentScreen instanceof HudEditorScreen) return; // o editor desenha o dele
        renderAll(event.resolution, false);
    }

    void renderAll(ScaledResolution res, boolean preview) {
        GlStateManager.pushMatrix();
        GlStateManager.enableBlend();
        for (HudModule m : modules) {
            if (!m.enabled() || (!preview && !m.hasContent())) continue;
            int[] p = position(m, res);
            m.render(p[0], p[1], preview);
        }
        GlStateManager.popMatrix();
    }

    /** Posição em pixels a partir da fração guardada, sem deixar sair da tela. */
    int[] position(HudModule m, ScaledResolution res) {
        int sw = res.getScaledWidth();
        int sh = res.getScaledHeight();
        int x = Math.round(m.cfg.x * sw);
        int y = Math.round(m.cfg.y * sh);
        x = Math.max(0, Math.min(x, sw - m.width()));
        y = Math.max(0, Math.min(y, sh - m.height()));
        return new int[]{x, y};
    }

    void moveTo(HudModule m, int x, int y, ScaledResolution res) {
        m.cfg.x = x / (float) res.getScaledWidth();
        m.cfg.y = y / (float) res.getScaledHeight();
    }

    void save() {
        config.save();
    }
}
