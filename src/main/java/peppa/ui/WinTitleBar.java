package peppa.ui;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import javafx.application.Platform;
import javafx.stage.Stage;

/**
 * Pinta a barra de título do Windows com a cor do launcher (em vez da faixa branca do sistema).
 * Windows 11: cor da barra, do texto e da borda. Windows 10: só o modo escuro. Outros sistemas: nada.
 * Se algo falhar, a janela continua normal com a barra padrão.
 */
final class WinTitleBar {
    private WinTitleBar() {}

    private interface Dwm extends StdCallLibrary {
        Dwm INSTANCE = Native.load("dwmapi", Dwm.class);
        int DwmSetWindowAttribute(HWND hwnd, int attr, IntByReference value, int size);
    }

    private static final int DARK_MODE = 20, BORDER_COLOR = 34, CAPTION_COLOR = 35, TEXT_COLOR = 36;

    /** Chame logo depois de stage.show() (e de novo se a janela for reaberta). */
    static void apply(Stage stage, int rgbBackground, int rgbText) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        paint(stage, rgbBackground, rgbText);
        // O JavaFX às vezes só termina de criar a janela nativa um instante depois: confere de novo.
        Platform.runLater(() -> paint(stage, rgbBackground, rgbText));
    }

    private static void paint(Stage stage, int bg, int text) {
        try {
            HWND hwnd = find(stage.getTitle());
            if (hwnd == null) { System.err.println("[barra] janela nao achada"); return; }
            Dwm dwm = Dwm.INSTANCE;
            int a = dwm.DwmSetWindowAttribute(hwnd, DARK_MODE, new IntByReference(1), 4);
            int b = dwm.DwmSetWindowAttribute(hwnd, CAPTION_COLOR, new IntByReference(colorref(bg)), 4);
            dwm.DwmSetWindowAttribute(hwnd, BORDER_COLOR, new IntByReference(colorref(bg)), 4);
            dwm.DwmSetWindowAttribute(hwnd, TEXT_COLOR, new IntByReference(colorref(text)), 4);
            // b != 0 é normal no Windows 10 (não tem cor de barra); só avisa se nem o modo escuro pegou.
            if (a != 0) System.err.printf("[barra] o Windows recusou o modo escuro (%x)%n", a);
        } catch (Throwable e) {
            // Sem DWM / sem JNA: fica a barra padrão do sistema.
            System.err.println("[barra] " + e);
        }
    }

    /** A janela visível deste processo com esse título (nunca a de outro Peppa Client aberto). */
    private static HWND find(String title) {
        int pid = Kernel32.INSTANCE.GetCurrentProcessId();
        HWND[] found = {null};
        User32.INSTANCE.EnumWindows((HWND h, Pointer data) -> {
            IntByReference owner = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(h, owner);
            if (owner.getValue() != pid || !User32.INSTANCE.IsWindowVisible(h)) return true;
            char[] buf = new char[256];
            int n = User32.INSTANCE.GetWindowText(h, buf, buf.length);
            if (new String(buf, 0, n).equals(title)) { found[0] = h; return false; }
            return true;
        }, null);
        return found[0];
    }

    /** 0xRRGGBB → COLORREF do Windows (0x00BBGGRR). */
    static int colorref(int rgb) {
        return ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);
    }
}
