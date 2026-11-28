package peppa;

import peppa.core.Dirs;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Ponto de entrada. Sem argumentos abre a interface; com argumentos roda o modo linha de comando
 * (útil para testes: --install, --launch, --javas, --list).
 */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        List<String> rest = new ArrayList<>();
        Path home = null;
        for (int i = 0; i < args.length; i++) {
            if ("--home".equals(args[i]) && i + 1 < args.length) home = Path.of(args[++i]);
            else rest.add(args[i]);
        }
        Dirs dirs = new Dirs(home != null ? home : Dirs.defaultRoot());
        if (rest.isEmpty()) {
            peppa.ui.PeppaApp.start(dirs);
        } else {
            int code;
            try {
                code = Cli.run(dirs, rest);
            } catch (Exception e) {
                System.err.println("Erro: " + e.getMessage());
                code = 1;
            }
            System.exit(code);
        }
    }
}
