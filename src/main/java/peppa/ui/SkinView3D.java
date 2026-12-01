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
    private static final int TEX_SCALE = 16;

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
        Image tex = upscale(skin, true);
        Image outerTex = upscale(skin, false);
        boolean modern = skin.getHeight() >= 64;
        PixelReader r = skin.getPixelReader();
        boolean slim = slimOverride != null ? slimOverride
                : modern && (r.getArgb(54, 24) >>> 24) == 0 && (r.getArgb(54, 30) >>> 24) == 0;
        int aw = slim ? 3 : 4;
        double tw = skin.getWidth();
        double th = skin.getHeight();

        PhongMaterial base = new PhongMaterial(Color.WHITE);
        base.setDiffuseMap(tex);
        base.setSpecularColor(Color.BLACK);
        PhongMaterial outer = new PhongMaterial(Color.WHITE);
        outer.setDiffuseMap(outerTex);
        outer.setSpecularColor(Color.BLACK);

        // cabeça: pivô no pescoço (y=-24)
        build(head, 0, -24, base, outer, 8, 8, 8, 0, 0, 32, 0, tw, th, -8, 0);
        // corpo
        build(body, 0, -24, base, outer, 8, 12, 4, 16, 16, modern ? 16 : -1, 32, tw, th, 0, 0);
        // braços: pivô no ombro
        build(rightArm, -(4 + aw / 2.0), -22, base, outer, aw, 12, 4, 40, 16, modern ? 40 : -1, 32, tw, th, -2, 0);
        if (modern) build(leftArm, 4 + aw / 2.0, -22, base, outer, aw, 12, 4, 32, 48, 48, 48, tw, th, -2, 0);
        else build(leftArm, 4 + aw / 2.0, -22, base, outer, aw, 12, 4, 40, 16, -1, 0, tw, th, -2, 0);
        // pernas: pivô no quadril (y=-12)
        build(rightLeg, -2, -12, base, outer, 4, 12, 4, 0, 16, modern ? 0 : -1, 32, tw, th, 0, 0);
        if (modern) build(leftLeg, 2, -12, base, outer, 4, 12, 4, 16, 48, 0, 48, tw, th, 0, 0);
        else build(leftLeg, 2, -12, base, outer, 4, 12, 4, 0, 16, -1, 0, tw, th, 0, 0);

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
     * (px,py) = articulação; dy = onde a caixa começa em relação à articulação (cabeça sobe, membros descem).
     */
    private static void build(Limb limb, double px, double py, PhongMaterial base, PhongMaterial outer, double w,
                              double h, double d, int u, int v, int ou, int ov, double tw, double th,
                              double dy, double unused) {
        limb.getChildren().clear();
        limb.setTranslateX(px);
        limb.setTranslateY(py);
        double top = dy; // cabeça: -8 (sobe a partir do pescoço); braços: -2 (ombro); corpo e pernas: 0
        MeshView b = box(w, h, d, u, v, tw, th, 0, base);
        b.setTranslateY(top);
        limb.getChildren().add(b);
        if (ou >= 0) {
            MeshView o = box(w, h, d, ou, ov, tw, th, 0.5, outer);
            o.setTranslateY(top);
            limb.getChildren().add(o);
        }
    }

    /**
     * Caixa com o mapeamento de textura do Minecraft. A caixa vai de y=0 (topo) até y=h, centrada em x e z;
     * a frente olha para a câmera (z negativo).
     */
    private static MeshView box(double w, double h, double d, int u, int v, double tw, double th, double grow,
                                PhongMaterial mat) {
        double x0 = -w / 2 - grow, x1 = w / 2 + grow;
        double y0 = -grow, y1 = h + grow;
        double z0 = -d / 2 - grow, z1 = d / 2 + grow;
        TriangleMesh m = new TriangleMesh();
        double e = 1.5 / TEX_SCALE; // recua 1,5 texel: não pega a cor do pixel vizinho na borda da face
        // cada face: 4 cantos (sup-esq, sup-dir, inf-dir, inf-esq) como vistos de fora + retângulo da textura
        face(m, new double[]{x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0}, u + d, v + d, w, h, tw, th, e);           // frente
        face(m, new double[]{x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1}, u + 2 * d + w, v + d, w, h, tw, th, e);   // costas
        face(m, new double[]{x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1}, u, v + d, d, h, tw, th, e);               // lado direito do personagem
        face(m, new double[]{x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0}, u + d + w, v + d, d, h, tw, th, e);       // lado esquerdo
        face(m, new double[]{x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0}, u + d, v, w, d, tw, th, e);               // topo
        face(m, new double[]{x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1}, u + d + w, v, w, d, tw, th, e);           // base
        MeshView mv = new MeshView(m);
        mv.setMaterial(mat);
        mv.setCullFace(CullFace.NONE);
        return mv;
    }

    private static void face(TriangleMesh m, double[] p, double tu, double tv, double tw0, double th0, double texW,
                             double texH, double e) {
        int pi = m.getPoints().size() / 3;
        int ti = m.getTexCoords().size() / 2;
        for (double c : p) m.getPoints().addAll((float) c);
        float u0 = (float) ((tu + e) / texW), u1 = (float) ((tu + tw0 - e) / texW);
        float v0 = (float) ((tv + e) / texH), v1 = (float) ((tv + th0 - e) / texH);
        m.getTexCoords().addAll(u0, v0, u1, v0, u1, v1, u0, v1);
        m.getFaces().addAll(pi, ti, pi + 2, ti + 2, pi + 1, ti + 1);
        m.getFaces().addAll(pi, ti, pi + 3, ti + 3, pi + 2, ti + 2);
    }

    /**
     * Amplia a skin sem suavizar (senão o JavaFX borra os pixels na textura 3D).
     * opaque = camada de dentro, sempre opaca. Na camada de fora, cada pixel fica totalmente visível ou totalmente
     * transparente (como o jogo faz), e o transparente herda a cor do vizinho: assim a borda não vira uma linha escura.
     */
    private static Image upscale(Image skin, boolean opaque) {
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
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if ((src[y * w + x] >>> 24) != 0) continue;
                    int[][] n = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    for (int[] d : n) {
                        int nx = x + d[0], ny = y + d[1];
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
        WritableImage out = new WritableImage(w * TEX_SCALE, h * TEX_SCALE);
        PixelWriter pw = out.getPixelWriter();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                for (int j = 0; j < TEX_SCALE; j++) {
                    for (int i = 0; i < TEX_SCALE; i++) pw.setArgb(x * TEX_SCALE + i, y * TEX_SCALE + j, c);
                }
            }
        }
        return out;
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
