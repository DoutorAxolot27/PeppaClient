package peppa.ui;

import javafx.application.Platform;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Baixa ícones de mods em segundo plano. Lê PNG/JPG/GIF e também WebP (via ImageIO + TwelveMonkeys),
 * que é o formato da maioria dos ícones do Modrinth.
 */
final class IconLoader {
    private static final int SIZE = 64;
    private static final Map<String, Image> CACHE = new ConcurrentHashMap<>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "peppa-icons");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();

    private IconLoader() {}

    /** Mostra o fallback na hora e troca pelo ícone real quando ele chegar. */
    static void load(String url, ImageView target, Image fallback) {
        target.setImage(fallback);
        if (url == null || url.isBlank()) return;
        Image cached = CACHE.get(url);
        if (cached != null) {
            target.setImage(cached);
            return;
        }
        target.setUserData(url);
        POOL.submit(() -> {
            Image img = fetch(url);
            if (img == null) return;
            CACHE.put(url, img);
            Platform.runLater(() -> {
                if (url.equals(target.getUserData())) target.setImage(img);
            });
        });
    }

    private static Image fetch(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "APSO-Studio/PeppaClient").GET().build();
            HttpResponse<byte[]> r = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() != 200) return null;
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(r.body()));
            if (src == null) return null;
            return toFx(scale(src));
        } catch (Exception e) {
            return null;
        }
    }

    private static BufferedImage scale(BufferedImage src) {
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double k = Math.min(SIZE / (double) src.getWidth(), SIZE / (double) src.getHeight());
        int w = (int) Math.round(src.getWidth() * k);
        int h = (int) Math.round(src.getHeight() * k);
        g.drawImage(src, (SIZE - w) / 2, (SIZE - h) / 2, w, h, null);
        g.dispose();
        return out;
    }

    private static Image toFx(BufferedImage img) {
        WritableImage fx = new WritableImage(img.getWidth(), img.getHeight());
        PixelWriter pw = fx.getPixelWriter();
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) pw.setArgb(x, y, img.getRGB(x, y));
        }
        return fx;
    }
}
