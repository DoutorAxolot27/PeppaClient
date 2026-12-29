package peppa.core;

/** Nome, versão e autoria do launcher (rodapé, checagem de atualização, logs). */
public final class AppInfo {
    public static final String NAME = "Peppa Client";
    public static final String VERSION = "0.3.21";
    public static final String AUTHOR = "DoutorAxolot27";
    public static final String STUDIO = "APSO Studio";
    public static final String REPO = "DoutorAxolot27/PeppaClient";
    public static final String REPO_URL = "https://github.com/" + REPO;
    /** Site da APSO Studio (parte do grupo EMGN). */
    public static final String SITE_URL = "https://emgngroup.com/apso/";

    private AppInfo() {}

    /** true se a versão a (ex.: "v0.3.0") for mais nova que b (ex.: "0.2.0"). */
    public static boolean isNewer(String a, String b) {
        int[] x = parse(a);
        int[] y = parse(b);
        for (int i = 0; i < 3; i++) if (x[i] != y[i]) return x[i] > y[i];
        return false;
    }

    private static int[] parse(String v) {
        int[] out = new int[3];
        if (v == null) return out;
        String[] p = v.replaceFirst("^[vV]", "").split("[.-]");
        for (int i = 0; i < 3 && i < p.length; i++) {
            try {
                out[i] = Integer.parseInt(p[i]);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }
}
