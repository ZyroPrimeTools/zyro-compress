package com.zyro.compress;

/**
 * Step 28 shared base: the one engine contract every tool
 * engine (steps 01-27, one class per tool) implements, so the
 * job queue, progress UI, save-and-verify and history never
 * need per-tool special cases again.
 *
 * Flow the queue drives: probe -> estimate -> run (progress,
 * cancellable) -> verify. Verify is measured on the real
 * output file; a tool never reports PASS from a guess.
 * Pure Java: Android types stay in the concrete engines.
 */
public interface ToolEngine<I, O> {

    /** What the input really is, measured before any work. */
    final class Probe {
        public final int kind;        // ToolRegistry kind flag
        public final long sizeBytes;
        public final long durationMs; // 0 when not timed media
        public final int width;       // 0 when unknown
        public final int height;

        public Probe(int kind, long sizeBytes, long durationMs,
                     int width, int height) {
            this.kind = kind;
            this.sizeBytes = Math.max(0, sizeBytes);
            this.durationMs = Math.max(0, durationMs);
            this.width = Math.max(0, width);
            this.height = Math.max(0, height);
        }
    }

    /** Honest pre-run estimate; -1 bytes means "not known",
     *  shown as unknown, never invented. */
    final class Estimate {
        public final long outputBytes;
        public final String note;

        public Estimate(long outputBytes, String note) {
            this.outputBytes = outputBytes;
            this.note = note == null ? "" : note;
        }

        public static Estimate unknown(String note) {
            return new Estimate(-1, note);
        }
    }

    /** Measured result of verify(); pass is null when the tool
     *  has no pass/fail rule (e.g. a plain convert). */
    final class Verification {
        public final boolean ok;
        public final long outputBytes;
        public final Boolean pass;
        public final String note;

        public Verification(boolean ok, long outputBytes,
                            Boolean pass, String note) {
            this.ok = ok;
            this.outputBytes = Math.max(0, outputBytes);
            this.pass = pass;
            this.note = note == null ? "" : note;
        }
    }

    interface Progress {
        void onProgress(int percent, String stage);
        boolean isCancelled();
    }

    /** Registry id of the tool this engine runs. */
    String toolId();

    Probe probe(I input) throws Exception;

    Estimate estimate(I input, Probe probe) throws Exception;

    /** Do the work. Must stop promptly when progress reports
     *  cancelled, and must never overwrite the original. */
    O run(I input, Progress progress) throws Exception;

    /** Ask a running job to stop; safe to call any time. */
    void cancel();

    /** Measure the real output; ok=false means do not save. */
    Verification verify(I input, O output) throws Exception;
}
