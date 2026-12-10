package de.gebetszeiten.app;

/** Store-Variante: Platzhalter, damit der gemeinsame Code unveraendert bleibt; es wird nichts installiert. */
final class InstallReceiver {

    interface Listener {
        void onInstallFailed(String message);
    }

    static volatile Listener listener;

    private InstallReceiver() {
    }
}
