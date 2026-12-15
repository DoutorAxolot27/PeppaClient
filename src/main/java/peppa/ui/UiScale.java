package peppa.ui;

import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.transform.Scale;

/**
 * Deixa a interface inteira maior em telas grandes: tudo é montado num tamanho "base" e ampliado por igual
 * (personagem, botão Jogar, cards, textos). Em monitor comum fica 100%, igual antes.
 */
final class UiScale extends Pane {
    /** Tamanho para o qual o layout foi pensado. */
    static final double BASE_W = 1280, BASE_H = 780;
    /** Menor tamanho que o conteúdo pode ter depois de dividir pela escala (o mesmo mínimo da janela). */
    private static final double MIN_W = 1100, MIN_H = 700;
    private static final double MAX = 2.5;

    private final Region child;
    private final Scale scale = new Scale(1, 1, 0, 0);
    /** 0 = automático; senão a escala escolhida em Configurações (1.25 = 125%). */
    private double manual;

    UiScale(Region child) {
        this.child = child;
        child.getTransforms().add(scale);
        getChildren().add(child);
    }

    void setManual(double s) {
        manual = s;
        requestLayout();
    }

    double current() {
        return scale.getX();
    }

    /** Automático: cresce junto com a janela, sem passar do que cabe na altura nem na largura. */
    static double pick(double w, double h, double manual) {
        double fit = Math.min(w / MIN_W, h / MIN_H);
        double s = manual > 0 ? manual : Math.min(w / BASE_W, h / BASE_H);
        s = Math.min(s, fit);
        return Math.max(1, Math.min(MAX, s));
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        double s = pick(w, h, manual);
        scale.setX(s);
        scale.setY(s);
        child.resizeRelocate(0, 0, w / s, h / s);
    }
}
