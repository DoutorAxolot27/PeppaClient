package peppa.core;

/** Recebe o andamento de instalação e lançamento. fraction &lt; 0 = indeterminado. */
public interface Progress {
    void update(String stage, double fraction);

    void log(String line);

    Progress CONSOLE = new Progress() {
        private String lastStage = "";
        private int lastPct = -1;

        @Override
        public synchronized void update(String stage, double fraction) {
            int pct = fraction < 0 ? -1 : (int) (fraction * 100);
            if (!stage.equals(lastStage) || (pct / 10 != lastPct / 10)) {
                System.out.println("[" + (pct < 0 ? "..." : pct + "%") + "] " + stage);
                lastStage = stage;
                lastPct = pct;
            }
        }

        @Override
        public void log(String line) {
            System.out.println(line);
        }
    };
}
