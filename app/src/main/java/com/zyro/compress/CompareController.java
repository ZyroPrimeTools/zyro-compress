package com.zyro.compress;

import android.content.Context;
import android.net.Uri;
import android.view.SurfaceView;

/**
 * Step 25 Compare controller: two Media3 ExoPlayer
 * engines (Step 29 VideoPlayerEngine, exact seek) driven
 * from ONE absolute shared clock. The old screen ran two
 * VideoViews with independent looping and a fraction-of-
 * each-duration seek, so unequal lengths compared
 * different moments and looped out of phase forever.
 *
 * Here the longer side sets the clock end, the shorter
 * side holds its last frame (Ended), small drift is
 * eased out with a 0.98x/1.02x follower speed instead of
 * a visible seek jump, and large drift seeks the follower
 * back to the master. Sound comes from one side only
 * (A, B or Mute). A side that cannot open (decoder busy
 * with two videos, unsupported codec, deleted file)
 * reports a plain error and the other side keeps playing
 * alone; sync is never claimed for a dead side.
 *
 * No file is created, changed or deleted by Compare.
 * Audio focus / headphone-unplug stay with the one
 * Ui.PlaybackGuard, exactly like the players.
 */
final class CompareController {

    interface Listener {
        void onSideError(boolean sideA, String plainText);
        void onSideFirstFrame(boolean sideA);
        void onSideBuffering(boolean sideA, boolean buffering);
        void onSideSize(boolean sideA, int width, int height);
        void onClockEnded();
    }

    private final VideoPlayerEngine engineA;
    private final VideoPlayerEngine engineB;
    private Listener listener;
    private Uri uriA;
    private Uri uriB;
    private long durationA;
    private long durationB;
    private boolean errorA;
    private boolean errorB;
    private boolean playing;
    private boolean loop = true;
    private int soundMode = Logic.COMPARE_SOUND_ORIGINAL;
    private boolean released;

    CompareController(Context context) {
        engineA = new VideoPlayerEngine(context);
        engineB = new VideoPlayerEngine(context);
        engineA.setListener(sideListener(true));
        engineB.setListener(sideListener(false));
    }

    private VideoPlayerEngine.Listener sideListener(
            final boolean sideA) {
        return new VideoPlayerEngine.Listener() {
            @Override public void onBuffering(boolean b) {
                if (listener != null) {
                    listener.onSideBuffering(sideA, b);
                }
            }
            @Override public void onFirstFrame() {
                if (listener != null) {
                    listener.onSideFirstFrame(sideA);
                }
            }
            @Override public void onPlayingChanged(
                    boolean isPlaying) {}
            @Override public void onEnded() {
                // One side ending is not the clock ending:
                // the shorter side holds its last frame and
                // the ticker ends/restarts the shared clock.
            }
            @Override public void onError(String plainText) {
                if (sideA) errorA = true; else errorB = true;
                if (listener != null) {
                    listener.onSideError(sideA, plainText);
                }
            }
            @Override public void onVideoSize(int w, int h) {
                if (listener != null) {
                    listener.onSideSize(sideA, w, h);
                }
            }
            @Override public void onTracksChanged() {}
            @Override public void onCues(String text) {}
        };
    }

    void setListener(Listener l) { listener = l; }

    void attach(boolean sideA, SurfaceView surface) {
        if (released || surface == null) return;
        (sideA ? engineA : engineB).attachSurface(surface);
    }

    void detach(boolean sideA, SurfaceView surface) {
        if (released || surface == null) return;
        (sideA ? engineA : engineB).detachSurface(surface);
    }

    /** Load both sides paused at the shared clock. */
    void load(Uri a, Uri b, long clockMs,
              long knownDurA, long knownDurB) {
        if (released) return;
        uriA = a;
        uriB = b;
        durationA = Math.max(0L, knownDurA);
        durationB = Math.max(0L, knownDurB);
        errorA = false;
        errorB = false;
        playing = false;
        if (a != null) {
            engineA.load(a, Logic.compareSideMs(clockMs,
                durationA), false);
        }
        if (b != null) {
            engineB.load(b, Logic.compareSideMs(clockMs,
                durationB), false);
        }
        applySound();
    }

    /** Reload one changed side at the same clock; the
     *  other side keeps its position and play state. */
    void reloadSide(boolean sideA, Uri uri, long clockMs,
                    long knownDurMs) {
        if (released) return;
        if (sideA) {
            uriA = uri;
            durationA = Math.max(0L, knownDurMs);
            errorA = false;
            if (uri != null) {
                engineA.load(uri, Logic.compareSideMs(
                    clockMs, durationA), playing
                    && !Logic.compareSideEnded(clockMs,
                        durationA));
            }
        } else {
            uriB = uri;
            durationB = Math.max(0L, knownDurMs);
            errorB = false;
            if (uri != null) {
                engineB.load(uri, Logic.compareSideMs(
                    clockMs, durationB), playing
                    && !Logic.compareSideEnded(clockMs,
                        durationB));
            }
        }
        applySound();
    }

    void setDurations(long durA, long durB) {
        if (durA > 0) durationA = durA;
        if (durB > 0) durationB = durB;
    }

    long durationA() {
        long d = engineA.durationMs();
        return d > 0 ? d : durationA;
    }

    long durationB() {
        long d = engineB.durationMs();
        return d > 0 ? d : durationB;
    }

    long clockDurationMs() {
        return Logic.compareClockMs(durationA(), durationB());
    }

    /** Shared clock position: master side A while it has
     *  frames left, then B (the longer side) to the end.
     *  A dead side never supplies the clock. */
    long clockMs() {
        if (released) return 0;
        if (uriA != null && !errorA) {
            long posA = engineA.positionMs();
            if (!Logic.compareSideEnded(posA, durationA())
                    || uriB == null || errorB) {
                return posA;
            }
        }
        if (uriB != null && !errorB) return engineB.positionMs();
        return uriA != null && !errorA
            ? engineA.positionMs() : 0;
    }

    boolean isPlaying() { return playing && !released; }
    boolean hasError(boolean sideA) {
        return sideA ? errorA : errorB;
    }
    boolean bothReady() {
        return uriA != null && uriB != null
            && !errorA && !errorB;
    }
    boolean anyReady() {
        return (uriA != null && !errorA)
            || (uriB != null && !errorB);
    }

    void setLoop(boolean value) { loop = value; }
    boolean loop() { return loop; }

    void play() {
        if (released || !anyReady()) return;
        long clock = clockMs();
        long end = clockDurationMs();
        if (end > 0 && clock >= end - 50) {
            seekClock(0);
            clock = 0;
        }
        playing = true;
        playSide(true, clock);
        playSide(false, clock);
    }

    private void playSide(boolean sideA, long clock) {
        Uri uri = sideA ? uriA : uriB;
        if (uri == null || hasError(sideA)) return;
        long dur = sideA ? durationA() : durationB();
        VideoPlayerEngine engine = sideA ? engineA : engineB;
        if (Logic.compareSideEnded(clock, dur)) {
            engine.pause();
            return;
        }
        engine.play();
    }

    void pause() {
        playing = false;
        if (released) return;
        engineA.pause();
        engineB.pause();
        engineA.setSpeed(1f);
        engineB.setSpeed(1f);
    }

    /** Seek both sides to the same absolute moment. */
    void seekClock(long clockMs) {
        if (released) return;
        long end = clockDurationMs();
        long clock = Math.max(0L, clockMs);
        if (end > 0) clock = Math.min(clock, end);
        if (uriA != null && !errorA) {
            engineA.seekTo(Logic.compareSideMs(clock,
                durationA()));
        }
        if (uriB != null && !errorB) {
            engineB.seekTo(Logic.compareSideMs(clock,
                durationB()));
        }
        if (playing) {
            playSide(true, clock);
            playSide(false, clock);
        }
    }

    /** Pause and step the shared clock by one frame. */
    long frameStep(int direction, int fpsA, int fpsB) {
        pause();
        long target = Logic.compareFrameStepMs(clockMs(),
            fpsA, fpsB, direction, clockDurationMs());
        seekClock(target);
        return target;
    }

    void setSoundMode(int mode) {
        soundMode = mode;
        applySound();
    }

    int soundMode() { return soundMode; }

    private void applySound() {
        if (released) return;
        engineA.setMuted(Logic.compareSideMuted(soundMode,
            true));
        engineB.setMuted(Logic.compareSideMuted(soundMode,
            false));
    }

    /**
     * Drift correction + clock-end handling, called by
     * the screen ticker while playing. Returns the clock
     * position for the transport. At the shared end both
     * sides restart together (loop) or pause honestly
     * (Play becomes Replay in the screen).
     */
    long tick() {
        if (released) return 0;
        long clock = clockMs();
        if (!playing) return clock;
        long end = clockDurationMs();
        if (end > 0 && clock >= end - 60) {
            if (loop) {
                seekClock(0);
                return 0;
            }
            pause();
            if (listener != null) listener.onClockEnded();
            return end;
        }
        // Follower correction only while both sides have
        // frames left; an ended side holds its last frame.
        if (bothReady()
                && !Logic.compareSideEnded(clock, durationA())
                && !Logic.compareSideEnded(clock, durationB())) {
            long master = engineA.positionMs();
            long follower = engineB.positionMs();
            int decision = Logic.compareSyncDecision(master,
                follower);
            if (decision == Logic.COMPARE_SYNC_SEEK) {
                engineB.seekTo(master);
                engineB.setSpeed(1f);
            } else {
                engineB.setSpeed(
                    Logic.compareSyncSpeed(decision));
            }
        }
        return clock;
    }

    /** Release both players exactly once. */
    void release() {
        if (released) return;
        released = true;
        playing = false;
        listener = null;
        engineA.release();
        engineB.release();
    }
}
