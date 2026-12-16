package peppa.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NewsTextTest {
    private static final String BODY = """
            **Baixe o `PeppaClient_0.3.17_x64-setup.exe`** (instalador). Prefere sem instalar? Use o `.zip`.

            ### Novidades
            - **Cresce em tela grande:** a interface aumenta. Veja [o site](https://example.com).
            - Barra de baixo alinhada.

            > O Windows pode mostrar "Editor desconhecido": clique em **Mais informações**.

            ---

            **Download `PeppaClient_0.3.17_x64-setup.exe`** (installer), or the `.zip` if you don't want to install.

            ### What's new
            - **Grows with big screens:** the whole interface scales with the window.
            """;

    @Test
    void portugueseBlockWithoutMarkdown() {
        String pt = NewsPage.releaseText(BODY, true);
        assertTrue(pt.startsWith("Novidades"), pt);
        assertTrue(pt.contains("•  Cresce em tela grande: a interface aumenta. Veja o site."), pt);
        assertFalse(pt.contains(">"), pt);
        assertFalse(pt.contains("**") || pt.contains("###") || pt.contains("---") || pt.contains("https://"), pt);
        assertFalse(pt.contains("setup.exe") || pt.contains("What's new"), pt);
    }

    @Test
    void englishBlock() {
        String en = NewsPage.releaseText(BODY, false);
        assertTrue(en.startsWith("What's new"), en);
        assertFalse(en.contains("Novidades"), en);
    }

    @Test
    void oldFormatWithHeaders() {
        String body = "## 🇺🇸 English\n- New thing\n\n## 🇧🇷 Português\n- Coisa nova\n";
        assertEquals("•  Coisa nova", NewsPage.releaseText(body, true));
        assertEquals("•  New thing", NewsPage.releaseText(body, false));
    }
}
