package peppa.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;

/** Fabric e Quilt: o servidor de metadados entrega um JSON de versão pronto que herda do vanilla. */
public final class FabricInstaller {
    private final Dirs dirs;
    private final Downloader downloader;

    public FabricInstaller(Dirs dirs, Downloader downloader) {
        this.dirs = dirs;
        this.downloader = downloader;
    }

    private static String meta(String loader) {
        return "quilt".equals(loader) ? "https://meta.quiltmc.org/v3/versions/loader/"
                : "https://meta.fabricmc.net/v2/versions/loader/";
    }

    /** loader = "fabric" ou "quilt". version pode ser "latest". */
    public String install(String loader, String mc, String version, Progress pr) throws IOException {
        if (version == null || version.isBlank() || "latest".equals(version)) version = latest(loader, mc);
        pr.update(I18n.t("progress.installLoader", "quilt".equals(loader) ? "Quilt" : "Fabric", version), -1);
        JsonObject profile = Json.parse(downloader.fetchString(meta(loader) + mc + "/" + version + "/profile/json"));
        String id = Json.str(profile, "id");
        if (!Files.exists(dirs.versionJson(id))) Json.write(dirs.versionJson(id), profile);
        return id;
    }

    private String latest(String loader, String mc) throws IOException {
        String text = downloader.fetchString(meta(loader) + mc);
        for (JsonElement el : com.google.gson.JsonParser.parseString(text).getAsJsonArray()) {
            return Json.str(Json.obj(el.getAsJsonObject(), "loader"), "version");
        }
        throw new IOException("Nenhuma versão de " + loader + " para " + mc);
    }
}
