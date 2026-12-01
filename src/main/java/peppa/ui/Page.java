package peppa.ui;

import javafx.scene.Node;

/** Uma página do launcher (início, amigos, skins, Newz, modpack, config). */
interface Page {
    Node node();

    /** Recarrega o que depende de conta, perfil ou modo. */
    void refresh();

    /** Chamado quando a página aparece na tela. */
    default void shown() {}

    /** Chamado quando outra página toma o lugar desta. */
    default void hidden() {}
}
