package peppa.ui;

import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.AmbientLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.PointLight;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Translate;
import javafx.util.Duration;

import java.util.Random;

/**
 * Personagem 3D montado a partir da skin (64x64 ou 64x32): cabeça, corpo, braços (normais ou finos) e pernas,
 * com a camada externa um pouco maior por cima, como no jogo. Cada conta ganha uma pose própria
 * (sorteada a partir do UUID, então é sempre a mesma). Arrastar gira; clicar dá uma volta.
 */
final class SkinView3D extends Pane {

    private final Group model = new Group();
    private final Rotate yaw = new Rotate(0, Rotate.Y_AXIS);
    private final Rotate pitch = new Rotate(0, Rotate.X_AXIS);
    private final SubScene sub;
    private final Limb head = new Limb();
    private final Limb body = new Limb();
    private final Limb rightArm = new Limb();
    private final Limb leftArm = new Limb();
    private final Limb rightLeg = new Limb();
    private final Limb leftLeg = new Limb();
    private Pose pose = Pose.IDLE;
    private double baseYaw;
    private double dragX;
    private double dragYaw;
    private boolean dragged;

    /** Uma parte do corpo que gira em volta da articulação (ombro, quadril, pescoço). */
    private static final class Limb extends Group {
        final Rotate rx = new Rotate(0, Rotate.X_AXIS);
        final Rotate ry = new Rotate(0, Rotate.Y_AXIS);
        final Rotate rz = new Rotate(0, Rotate.Z_AXIS);

        Limb() {
            getTransforms().addAll(rz, ry, rx);
        }

        void set(double x, double y, double z) {
            rx.setAngle(x);
            ry.setAngle(y);
            rz.setAngle(z);
        }
    }

    /** Ângulos (graus) de cada parte: cabeça (x,y,z), braço direito/esquerdo (x,z), pernas (x,z). */
    record Pose(String name, double headX, double headY, double headZ, double raX, double raZ, double laX, double laZ,
                double rlX, double rlZ, double llX, double llZ, double bodyY) {
        static final Pose IDLE = new Pose("parado", 0, 0, 0, 0, 6, 0, -6, 0, 0, 0, 0, 0);
        static final Pose[] ALL = {
                IDLE,
                new Pose("acenando", -5, 12, 4, 0, 150, 6, -8, 0, 2, 0, -2, 0),
                new Pose("andando", 0, -12, 0, 35, 4, -35, -4, -28, 0, 28, 0, 0),
                new Pose("comemorando", -14, 0, 0, 0, 160, 0, -160, 0, 6, 0, -6, 0),
                new Pose("luta", 6, 18, 0, -75, 10, -40, -12, -14, 6, 16, -8, -12),
                new Pose("pensando", 12, -18, 8, -95, -28, 4, -6, 0, 0, 6, -4, 6),
                new Pose("descansando", 4, 22, -6, 8, 22, -8, -22, 6, 12, -6, -12, 0),
                new Pose("apontando", -6, 26, 0, -90, 4, 10, -6, 0, 3, 0, -3, 14),
                new Pose("dancando", -8, -16, 10, -30, 120, 30, -40, 20, 10, -12, -4, -10),
        };

        static Pose forSeed(long seed) {
            Random r = new Random(seed);
            Pose p = ALL[1 + r.nextInt(ALL.length - 1)];
            double j = 6; // pequena variação para ninguém ficar idêntico
            return new Pose(p.name, p.headX + jitter(r, j), p.headY + jitter(r, j * 2), p.headZ + jitter(r, j / 2),
                    p.raX + jitter(r, j), p.raZ + jitter(r, j), p.laX + jitter(r, j), p.laZ + jitter(r, j),
                    p.rlX + jitter(r, j / 2), p.rlZ, p.llX + jitter(r, j / 2), p.llZ, p.bodyY + jitter(r, j));
        }

        private static double jitter(Random r, double amount) {
            return (r.nextDouble() * 2 - 1) * amount;
        }
    }

    SkinView3D(double width, double height) {
        setPrefSize(width, height);
        setMinSize(width, height);
        setMaxSize(width, height);
        model.getChildren().addAll(head, body, rightArm, leftArm, rightLeg, leftLeg);
        model.getTransforms().addAll(yaw, pitch);
        pitch.setAngle(-6);

        // 1 pixel da skin = 1 unidade. Pés em y=0, cabeça em y=-32 (no JavaFX o y cresce para baixo).
        Group world = new Group(model);
        world.getTransforms().add(new Translate(0, 17.5, 0));
        AmbientLight ambient = new AmbientLight(Color.gray(0.62));
        PointLight key = new PointLight(Color.gray(0.55));
        key.setTranslateX(-60);
        key.setTranslateY(-70);
        key.setTranslateZ(-90);
        Group root3d = new Group(world, ambient, key);

        PerspectiveCamera cam = new PerspectiveCamera(true);
        cam.setFieldOfView(30);
        cam.setNearClip(1);
        cam.setFarClip(1000);
        cam.setTranslateZ(-74);
        cam.setTranslateY(-1);

        sub = new SubScene(root3d, width, height, true, SceneAntialiasing.BALANCED);
        sub.setFill(Color.TRANSPARENT);
        sub.setCamera(cam);
        getChildren().add(sub);

        setOnMousePressed(e -> {
            dragX = e.getSceneX();
            dragYaw = yaw.getAngle();
            dragged = false;
        });
        setOnMouseDragged(e -> {
            double dx = e.getSceneX() - dragX;
            if (Math.abs(dx) > 3) dragged = true;
            yaw.setAngle(dragYaw - dx * 0.8);
        });
        setOnMouseReleased(e -> {
            if (!dragged) spin();
        });
        setStyle("-fx-cursor: hand;");
        startIdle();
    }

    /** Troca a skin e a pose (seed = identificador da conta; mesma conta, mesma pose). */
    void setSkin(Image skin, long seed) {
        setSkin(skin, seed, null);
    }

    /** @param slimOverride true = braços finos, false = normais, null = descobre pela skin */
    void setSkin(Image skin, long seed, Boolean slimOverride) {
        skin = SkinRenderer.normalize(skin);
        boolean modern = skin.getHeight() >= 64;
        PixelReader r = skin.getPixelReader();
        boolean slim = slimOverride != null ? slimOverride
                : modern && (r.getArgb(54, 24) >>> 24) == 0 && (r.getArgb(54, 30) >>> 24) == 0;
        int aw = slim ? 3 : 4;
        // Cada face ganha um lugar próprio numa textura nova, com margem repetindo a cor da borda.
        // Na textura original as partes ficam coladas; vista de longe, a placa de vídeo mistura a borda
        // com a parte vizinha e aparecem linhas finas nas beiradas.
        Atlas baseAtlas = new Atlas(pixels(skin, true), (int) skin.getWidth());
        Atlas outerAtlas = new Atlas(pixels(skin, false), (int) skin.getWidth());

        // cabeça: pivô no pescoço (y=-24)
        build(head, 0, -24, baseAtlas, outerAtlas, 8, 8, 8, 0, 0, 32, 0, -8);
        // corpo
        build(body, 0, -24, baseAtlas, outerAtlas, 8, 12, 4, 16, 16, modern ? 16 : -1, 32, 0);
        // braços: pivô no ombro
        build(rightArm, -(4 + aw / 2.0), -22, baseAtlas, outerAtlas, aw, 12, 4, 40, 16, modern ? 40 : -1, 32, -2);
        if (modern) build(leftArm, 4 + aw / 2.0, -22, baseAtlas, outerAtlas, aw, 12, 4, 32, 48, 48, 48, -2);
        else build(leftArm, 4 + aw / 2.0, -22, baseAtlas, outerAtlas, aw, 12, 4, 40, 16, -1, 0, -2);
        // pernas: pivô no quadril (y=-12)
        build(rightLeg, -2, -12, baseAtlas, outerAtlas, 4, 12, 4, 0, 16, modern ? 0 : -1, 32, 0);
        if (modern) build(leftLeg, 2, -12, baseAtlas, outerAtlas, 4, 12, 4, 16, 48, 0, 48, 0);
        else build(leftLeg, 2, -12, baseAtlas, outerAtlas, 4, 12, 4, 0, 16, -1, 0, 0);

        PhongMaterial base = new PhongMaterial(Color.WHITE);
        base.setDiffuseMap(baseAtlas.image());
        base.setSpecularColor(Color.BLACK);
        PhongMaterial outer = new PhongMaterial(Color.WHITE);
        outer.setDiffuseMap(outerAtlas.image());
        outer.setSpecularColor(Color.BLACK);
        for (Limb l : new Limb[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) {
            for (javafx.scene.Node n : l.getChildren()) {
                MeshView mv = (MeshView) n;
                mv.setMaterial("outer".equals(mv.getUserData()) ? outer : base);
            }
        }

        pose = Pose.forSeed(seed);
        baseYaw = new Random(seed * 31 + 7).nextInt(50) - 25;
        yaw.setAngle(baseYaw);
        applyPose(0);
    }

    String poseName() {
        return pose.name();
    }

    /**
     * Monta uma parte: a caixa base e (se ou >= 0) a camada externa 0,5 maior de cada lado.
     * (px,py) = articulação; top = onde a caixa começa em relação à articulação (cabeça sobe, membros descem).
     */
    private static void build(Limb limb, double px, double py, Atlas base, Atlas outer, int w, int h, int d,
                              int u, int v, int ou, int ov, double top) {
        limb.getChildren().clear();
        limb.setTranslateX(px);
        limb.setTranslateY(py);
        MeshView b = box(w, h, d, u, v, 0, base);
        b.setTranslateY(top);
        b.setUserData("base");
        limb.getChildren().add(b);
        if (ou >= 0) {
            MeshView o = box(w, h, d, ou, ov, 0.5, outer);
            o.setTranslateY(top);
            o.setUserData("outer");
            limb.getChildren().add(o);
        }
    }

    /**
     * Caixa com o mapeamento de textura do Minecraft. A caixa vai de y=0 (topo) até y=h, centrada em x e z;
     * a frente olha para a câmera (z negativo). Cada face pega o seu pedaço da skin e ganha um lugar no atlas.
     */
    private static MeshView box(int w, int h, int d, int u, int v, double grow, Atlas atlas) {
        double x0 = -w / 2.0 - grow, x1 = w / 2.0 + grow;
        double y0 = -grow, y1 = h + grow;
        double z0 = -d / 2.0 - grow, z1 = d / 2.0 + grow;
        TriangleMesh m = new TriangleMesh();
        // cada face: 4 cantos (sup-esq, sup-dir, inf-dir, inf-esq) como vistos de fora + retângulo da skin
        face(m, new double[]{x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0}, atlas.add(u + d, v + d, w, h));           // frente
        face(m, new double[]{x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1}, atlas.add(u + 2 * d + w, v + d, w, h));   // costas
        face(m, new double[]{x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1}, atlas.add(u, v + d, d, h));               // lado direito do personagem
        face(m, new double[]{x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0}, atlas.add(u + d + w, v + d, d, h));       // lado esquerdo
        face(m, new double[]{x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0}, atlas.add(u + d, v, w, d));               // topo
        face(m, new double[]{x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1}, atlas.add(u + d + w, v, w, d));           // base
        MeshView mv = new MeshView(m);
        mv.setCullFace(CullFace.NONE);
        return mv;
    }

    private static void face(TriangleMesh m, double[] p, float[] uv) {
        int pi = m.getPoints().size() / 3;
        int ti = m.getTexCoords().size() / 2;
        for (double c : p) m.getPoints().addAll((float) c);
        m.getTexCoords().addAll(uv[0], uv[1], uv[2], uv[1], uv[2], uv[3], uv[0], uv[3]);
        m.getFaces().addAll(pi, ti, pi + 2, ti + 2, pi + 1, ti + 1);
        m.getFaces().addAll(pi, ti, pi + 3, ti + 3, pi + 2, ti + 2);
    }

    /**
     * Pixels da skin prontos para o 3D. opaque = camada de dentro, sempre opaca. Na camada de fora, cada pixel
     * fica totalmente visível ou totalmente transparente (como o jogo faz), e o transparente herda a cor do
     * vizinho: assim a borda não vira uma linha escura.
     */
    private static int[] pixels(Image skin, boolean opaque) {
        int w = (int) skin.getWidth();
        int h = (int) skin.getHeight();
        PixelReader r = skin.getPixelReader();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = r.getArgb(x, y);
                px[y * w + x] = opaque ? (c | 0xFF000000) : ((c >>> 24) >= 0x80 ? (c | 0xFF000000) : (c & 0x00FFFFFF));
            }
        }
        if (!opaque) {
            int[] src = px.clone();
            int[][] n = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if ((src[y * w + x] >>> 24) != 0) continue;
                    for (int[] dd : n) {
                        int nx = x + dd[0], ny = y + dd[1];
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                        int c = src[ny * w + nx];
                        if ((c >>> 24) != 0) {
                            px[y * w + x] = c & 0x00FFFFFF;
                            break;
                        }
                    }
                }
            }
        }
        return px;
    }

    /**
     * Textura do 3D: cada face numa célula própria (grade de 9 x 8), com 2 pixels de margem que repetem a borda.
     * Ampliada 8x sem suavizar, para os pixels continuarem quadrados.
     */
    private static final class Atlas {
        private static final int SCALE = 8;
        private static final int PAD = 2;
        private static final int CELL_W = 8 + 2 * PAD;
        private static final int CELL_H = 12 + 2 * PAD;
        private static final int COLS = 9;
        private static final int ROWS = 8;
        private final int[] skin;
        private final int skinW;
        private final int[] px = new int[COLS * CELL_W * ROWS * CELL_H];
        private int next;

        Atlas(int[] skin, int skinW) {
            this.skin = skin;
            this.skinW = skinW;
        }

        private int width() {
            return COLS * CELL_W;
        }

        /** Copia o retângulo (sx, sy, w, h) da skin para a próxima célula. @return u0, v0, u1, v1 */
        float[] add(int sx, int sy, int w, int h) {
            int cx = (next % COLS) * CELL_W;
            int cy = (next / COLS) * CELL_H;
            next++;
            int skinH = skin.length / skinW;
            for (int y = -PAD; y < h + PAD; y++) {
                for (int x = -PAD; x < w + PAD; x++) {
                    // fora do retângulo: repete o pixel da borda mais próxima
                    int ix = sx + Math.max(0, Math.min(w - 1, x));
                    int iy = sy + Math.max(0, Math.min(h - 1, y));
                    int c = ix < skinW && iy < skinH ? skin[iy * skinW + ix] : 0;
                    px[(cy + PAD + y) * width() + cx + PAD + x] = c;
                }
            }
            float aw = width() * SCALE;
            float ah = ROWS * CELL_H * SCALE;
            float e = 0.5f; // meio texel para dentro
            return new float[]{((cx + PAD) * SCALE + e) / aw, ((cy + PAD) * SCALE + e) / ah,
                    ((cx + PAD + w) * SCALE - e) / aw, ((cy + PAD + h) * SCALE - e) / ah};
        }

        Image image() {
            int w = width();
            int h = ROWS * CELL_H;
            WritableImage out = new WritableImage(w * SCALE, h * SCALE);
            PixelWriter pw = out.getPixelWriter();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int c = px[y * w + x];
                    if (c == 0) continue;
                    for (int j = 0; j < SCALE; j++) {
                        for (int i = 0; i < SCALE; i++) pw.setArgb(x * SCALE + i, y * SCALE + j, c);
                    }
                }
            }
            return out;
        }
    }

    /** Pose + respiração leve (t em segundos). */
    private void applyPose(double t) {
        double breathe = Math.sin(t * 1.6);
        Pose p = pose;
        head.set(p.headX() + breathe * 1.2, p.headY(), p.headZ());
        body.set(0, p.bodyY(), 0);
        rightArm.set(p.raX() + breathe * 2, 0, p.raZ() + breathe * 1.5);
        leftArm.set(p.laX() - breathe * 2, 0, p.laZ() - breathe * 1.5);
        rightLeg.set(p.rlX(), 0, p.rlZ());
        leftLeg.set(p.llX(), 0, p.llZ());
        model.setTranslateY(breathe * 0.35);
    }

    private void startIdle() {
        long start = System.nanoTime();
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                applyPose((now - start) / 1e9);
            }
        }.start();
    }

    /** Clique: uma volta completa e volta para o ângulo da pose. */
    private void spin() {
        double from = yaw.getAngle();
        Timeline tl = new Timeline(new KeyFrame(Duration.ZERO, new KeyValue(yaw.angleProperty(), from)),
                new KeyFrame(Duration.millis(700), new KeyValue(yaw.angleProperty(), baseYaw + 360, Interpolator.EASE_BOTH)));
        tl.setOnFinished(e -> yaw.setAngle(baseYaw));
        tl.play();
    }
}
