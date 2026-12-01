package peppa.ui;

import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

/**
 * Monta o "boneco" 2D a partir de uma skin do Minecraft (64x64 ou o formato antigo 64x32),
 * de frente ou de costas, com braços finos (Alex) ou normais (Steve), e a camada externa por cima.
 */
final class SkinRenderer {
    private static final int W = 16;
    private static final int H = 32;

    private SkinRenderer() {}

    /**
     * Skins antigas (64x32) às vezes têm a camada do chapéu toda preenchida, sem nenhum pixel transparente.
     * O jogo ignora o chapéu nesse caso; aqui fazemos o mesmo para o rosto não sumir.
     */
    static Image normalize(Image skin) {
        if (skin.getHeight() >= 64) return skin;
        PixelReader r = skin.getPixelReader();
        for (int y = 0; y < 16; y++) {
            for (int x = 32; x < 64; x++) {
                if ((r.getArgb(x, y) >>> 24) < 0x80) return skin; // já tem transparência: chapéu de verdade
            }
        }
        int w = (int) skin.getWidth();
        int h = (int) skin.getHeight();
        WritableImage out = new WritableImage(w, h);
        PixelWriter pw = out.getPixelWriter();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean hat = y < 16 && x >= 32;
                pw.setArgb(x, y, hat ? 0 : r.getArgb(x, y));
            }
        }
        return out;
    }

    static WritableImage body(Image skin, boolean back, int scale) {
        return body(skin, back, scale, null);
    }

    /** @param slimOverride true = braços finos, false = normais, null = descobre pela skin */
    static WritableImage body(Image skin, boolean back, int scale, Boolean slimOverride) {
        skin = normalize(skin);
        PixelReader r = skin.getPixelReader();
        boolean modern = skin.getHeight() >= 64;
        boolean slim = slimOverride != null ? slimOverride : modern && alpha(r, 54, 24) == 0 && alpha(r, 54, 30) == 0;
        int aw = slim ? 3 : 4;
        int[] c = new int[W * H];

        if (!back) {
            part(r, c, 8, 8, 8, 8, 4, 0, false);                         // cabeça
            part(r, c, 20, 20, 8, 12, 4, 8, false);                      // corpo
            part(r, c, 44, 20, aw, 12, 4 - aw, 8, false);                // braço direito (lado esquerdo da tela)
            if (modern) part(r, c, 36, 52, aw, 12, 12, 8, false);         // braço esquerdo
            else part(r, c, 44, 20, aw, 12, 12, 8, true);
            part(r, c, 4, 20, 4, 12, 4, 20, false);                      // perna direita
            if (modern) part(r, c, 20, 52, 4, 12, 8, 20, false);          // perna esquerda
            else part(r, c, 4, 20, 4, 12, 8, 20, true);
            // camada externa (chapéu, jaqueta, mangas, calça)
            over(r, c, 40, 8, 8, 8, 4, 0, false);
            if (modern) {
                over(r, c, 20, 36, 8, 12, 4, 8, false);
                over(r, c, 44, 36, aw, 12, 4 - aw, 8, false);
                over(r, c, 52, 52, aw, 12, 12, 8, false);
                over(r, c, 4, 36, 4, 12, 4, 20, false);
                over(r, c, 4, 52, 4, 12, 8, 20, false);
            }
        } else {
            int rb = 44 + aw + 4;      // costas do braço direito: 52 (normal) ou 51 (fino)
            int lb = 36 + aw + 4;      // costas do braço esquerdo: 44 ou 43
            part(r, c, 24, 8, 8, 8, 4, 0, false);
            part(r, c, 32, 20, 8, 12, 4, 8, false);
            part(r, c, rb, 20, aw, 12, 12, 8, false);
            if (modern) part(r, c, lb, 52, aw, 12, 4 - aw, 8, false);
            else part(r, c, rb, 20, aw, 12, 4 - aw, 8, true);
            part(r, c, 12, 20, 4, 12, 8, 20, false);
            if (modern) part(r, c, 28, 52, 4, 12, 4, 20, false);
            else part(r, c, 12, 20, 4, 12, 4, 20, true);
            over(r, c, 56, 8, 8, 8, 4, 0, false);
            if (modern) {
                over(r, c, 32, 36, 8, 12, 4, 8, false);
                over(r, c, rb, 36, aw, 12, 12, 8, false);
                over(r, c, lb + 16, 52, aw, 12, 4 - aw, 8, false);
                over(r, c, 12, 36, 4, 12, 8, 20, false);
                over(r, c, 12, 52, 4, 12, 4, 20, false);
            }
        }
        return upscale(c, W, H, scale);
    }

    /** Só o rosto (com o chapéu), para avatares. */
    static WritableImage head(Image skin, int scale) {
        skin = normalize(skin);
        PixelReader r = skin.getPixelReader();
        int[] c = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                c[y * 8 + x] = r.getArgb(8 + x, 8 + y) | 0xFF000000;
                int o = r.getArgb(40 + x, 8 + y);
                if ((o >>> 24) > 0) c[y * 8 + x] = o | 0xFF000000;
            }
        }
        return upscale(c, 8, 8, scale);
    }

    /** Skin própria do launcher (arte nossa), nas cores do modo: usada quando o jogador não tem skin. */
    static WritableImage placeholder(boolean george) {
        WritableImage img = new WritableImage(64, 64);
        PixelWriter w = img.getPixelWriter();
        int skin = 0xFFF2B9A2, hair = george ? 0xFF2A3BD6 : 0xFFD8124B, shirt = george ? 0xFF3A46FF : 0xFFFF1654;
        int shirtDark = george ? 0xFF2630B8 : 0xFFC80F43, pants = 0xFF3B2557, shoes = 0xFF22142B;
        fill(w, 0, 0, 32, 16, skin);                 // cabeça (todas as faces)
        fill(w, 8, 0, 16, 8, hair);                  // topo
        fill(w, 0, 8, 32, 3, hair);                  // franja em volta
        fill(w, 24, 8, 8, 8, hair);                  // nuca
        fill(w, 10, 12, 1, 1, 0xFFFFFFFF);           // olhos
        fill(w, 11, 12, 1, 1, 0xFF7F47FF);
        fill(w, 13, 12, 1, 1, 0xFF7F47FF);
        fill(w, 14, 12, 1, 1, 0xFFFFFFFF);
        fill(w, 11, 14, 3, 1, 0xFFC9786A);           // boca
        fill(w, 16, 16, 24, 16, shirt);              // corpo
        fill(w, 20, 26, 8, 2, shirtDark);            // faixa
        fill(w, 32, 26, 8, 2, shirtDark);
        fill(w, 40, 16, 16, 16, shirt);              // braço direito (manga)
        fill(w, 40, 26, 16, 6, skin);                // mão
        fill(w, 32, 48, 16, 16, shirt);              // braço esquerdo
        fill(w, 32, 58, 16, 6, skin);
        fill(w, 0, 16, 16, 16, pants);               // perna direita
        fill(w, 0, 29, 16, 3, shoes);
        fill(w, 16, 48, 16, 16, pants);              // perna esquerda
        fill(w, 16, 61, 16, 3, shoes);
        return img;
    }

    private static void fill(PixelWriter w, int x, int y, int ww, int hh, int argb) {
        for (int j = 0; j < hh; j++) for (int i = 0; i < ww; i++) w.setArgb(x + i, y + j, argb);
    }

    private static int alpha(PixelReader r, int x, int y) {
        return r.getArgb(x, y) >>> 24;
    }

    private static void part(PixelReader r, int[] c, int sx, int sy, int w, int h, int dx, int dy, boolean mirror) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int px = r.getArgb(sx + (mirror ? w - 1 - x : x), sy + y);
                c[(dy + y) * W + dx + x] = px | 0xFF000000; // camada base é sempre opaca
            }
        }
    }

    private static void over(PixelReader r, int[] c, int sx, int sy, int w, int h, int dx, int dy, boolean mirror) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int px = r.getArgb(sx + (mirror ? w - 1 - x : x), sy + y);
                if ((px >>> 24) > 0x40) c[(dy + y) * W + dx + x] = px | 0xFF000000;
            }
        }
    }

    private static WritableImage upscale(int[] c, int w, int h, int s) {
        WritableImage out = new WritableImage(w * s, h * s);
        PixelWriter pw = out.getPixelWriter();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int px = c[y * w + x];
                if (px == 0) continue;
                for (int j = 0; j < s; j++) for (int i = 0; i < s; i++) pw.setArgb(x * s + i, y * s + j, px);
            }
        }
        return out;
    }
}
