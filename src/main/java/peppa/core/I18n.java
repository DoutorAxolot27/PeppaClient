package peppa.core;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Traduções do launcher. Os textos ficam em src/main/resources/peppa/i18n/messages_*.properties (UTF-8).
 * O arquivo sem sufixo é o português do Brasil, usado também quando falta alguma frase.
 */
public final class I18n {
    public record Lang(String code, String label, Locale locale) {
        @Override
        public String toString() {
            return label;
        }
    }

    public static final List<Lang> LANGS = List.of(
            new Lang("pt-BR", "Português (Brasil)", Locale.forLanguageTag("pt-BR")),
            new Lang("en", "English", Locale.ENGLISH),
            new Lang("es", "Español", Locale.forLanguageTag("es")),
            new Lang("ru", "Русский", Locale.forLanguageTag("ru")),
            new Lang("ja", "日本語", Locale.JAPANESE),
            new Lang("zh", "中文 (简体)", Locale.SIMPLIFIED_CHINESE));

    private static Lang current = LANGS.get(0);
    private static ResourceBundle bundle = load(current);

    private I18n() {}

    public static Lang lang(String code) {
        for (Lang l : LANGS) if (l.code().equalsIgnoreCase(code)) return l;
        return LANGS.get(0);
    }

    /** Idioma do sistema, se for um dos suportados; senão português. */
    public static String systemDefault() {
        String l = Locale.getDefault().getLanguage();
        for (Lang x : LANGS) if (x.locale().getLanguage().equals(l)) return x.code();
        return "pt-BR";
    }

    public static synchronized void set(String code) {
        current = lang(code);
        bundle = load(current);
    }

    public static Lang current() {
        return current;
    }

    public static boolean portuguese() {
        return current.code().startsWith("pt");
    }

    private static ResourceBundle load(Lang l) {
        // pt-BR é o arquivo base (sem sufixo); para ele, não deixa cair no idioma do sistema.
        Locale loc = l.code().equals("pt-BR") ? Locale.ROOT : l.locale();
        return ResourceBundle.getBundle("peppa.i18n.messages", loc,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    /** Texto traduzido; {0}, {1}… são trocados pelos argumentos. Chave desconhecida volta a própria chave. */
    public static String t(String key, Object... args) {
        String s;
        try {
            s = bundle.getString(key);
        } catch (MissingResourceException e) {
            return key;
        }
        if (args.length == 0) return s;
        return new MessageFormat(s.replace("'", "''"), current.locale()).format(args);
    }
}
