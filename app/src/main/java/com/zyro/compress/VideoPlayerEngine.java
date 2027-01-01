package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.view.SurfaceView;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.exoplayer.ExoPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 29: the Video Player's own high-level engine, on
 * Media3 ExoPlayer 1.11.2 stable (official current method;
 * 1.12 is release candidate only, never shipped here).
 *
 * One engine instance per viewer, reused across filmstrip
 * entries: entry change is setMediaItem + prepare, never a
 * new player per swipe. Accurate seeking (exact seek
 * parameters), pitch-corrected speed, real track selection
 * for audio/subtitles, cue delivery for the subtitle overlay,
 * and plain-language errors.
 *
 * Audio focus and headphone-unplug stay with the one
 * Ui.PlaybackGuard (Step 28): it pauses on call / other app /
 * unplug and NEVER auto-resumes, which is the owner rule.
 * ExoPlayer's own focus handling would resume by itself
 * after a transient loss, so handleAudioFocus and
 * handleAudioBecomingNoisy are off here and the guard is the
 * single authority for every sound in the app.
 */
public final class VideoPlayerEngine {

    public interface Listener {
        void onBuffering(boolean buffering);
        void onFirstFrame();
        void onPlayingChanged(boolean playing);
        void onEnded();
        void onError(String plainText);
        void onVideoSize(int width, int height);
        void onTracksChanged();
        void onCues(String text);
    }

    /** One selectable audio or subtitle track. */
    public static final class TrackChoice {
        public final boolean audio;
        public final String label;
        public final boolean selected;
        final Tracks.Group group;
        final int trackIndex;
        TrackChoice(boolean audio, String label, boolean selected,
                    Tracks.Group group, int trackIndex) {
            this.audio = audio;
            this.label = label;
            this.selected = selected;
            this.group = group;
            this.trackIndex = trackIndex;
        }
    }

    /** Real file facts for the Info panel, probed from the
     *  file itself, never guessed. Empty/0 means unknown. */
    public static final class Info {
        public String codec = "";
        public int width, height, fps;
        public long bitrate, sizeBytes, durationMs;
        public String hdr = "";
        public final List<String> audioTracks = new ArrayList<>();
        public final List<String> subtitleTracks =
            new ArrayList<>();
    }

    private final ExoPlayer player;
    private Listener listener;
    private boolean released = false;
    private int videoWidth = 0;
    private int videoHeight = 0;

    public VideoPlayerEngine(Context context) {
        AudioAttributes attrs = new AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build();
        player = new ExoPlayer.Builder(context)
            .setAudioAttributes(attrs, false)
            .setHandleAudioBecomingNoisy(false)
            .setSeekParameters(
                androidx.media3.exoplayer.SeekParameters.EXACT)
            .build();
        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(
                    int state) {
                if (listener == null) return;
                listener.onBuffering(
                    state == Player.STATE_BUFFERING);
                if (state == Player.STATE_ENDED) {
                    listener.onEnded();
                }
            }
            @Override public void onIsPlayingChanged(
                    boolean isPlaying) {
                if (listener != null) {
                    listener.onPlayingChanged(isPlaying);
                }
            }
            @Override public void onRenderedFirstFrame() {
                if (listener != null) listener.onFirstFrame();
            }
            @Override public void onPlayerError(
                    PlaybackException error) {
                if (listener != null) {
                    listener.onError(Logic.playerErrorText(
                        error == null ? 0 : error.errorCode));
                }
            }
            @Override public void onVideoSizeChanged(
                    VideoSize size) {
                if (size == null) return;
                int w = size.width;
                int h = size.height;
                if (size.unappliedRotationDegrees == 90
                        || size.unappliedRotationDegrees == 270) {
                    int t = w; w = h; h = t;
                }
                if (size.pixelWidthHeightRatio > 0
                        && Math.abs(size.pixelWidthHeightRatio
                            - 1f) > 0.01f) {
                    w = Math.round(w
                        * size.pixelWidthHeightRatio);
                }
                videoWidth = w;
                videoHeight = h;
                if (listener != null && w > 0 && h > 0) {
                    listener.onVideoSize(w, h);
                }
            }
            @Override public void onTracksChanged(Tracks tracks) {
                if (listener != null) {
                    listener.onTracksChanged();
                }
            }
            @Override public void onCues(CueGroup cueGroup) {
                if (listener == null) return;
                StringBuilder sb = new StringBuilder();
                if (cueGroup != null) {
                    for (Cue cue : cueGroup.cues) {
                        if (cue.text == null) continue;
                        String line = cue.text.toString().trim();
                        if (line.isEmpty()) continue;
                        if (sb.length() > 0) sb.append('\n');
                        sb.append(line);
                    }
                }
                listener.onCues(sb.toString());
            }
        });
    }

    public void setListener(Listener l) { listener = l; }

    public void attachSurface(SurfaceView surface) {
        if (!released) player.setVideoSurfaceView(surface);
    }

    public void detachSurface(SurfaceView surface) {
        if (!released && surface != null) {
            player.clearVideoSurfaceView(surface);
        }
    }

    /** Load one video. playWhenReady is the caller's explicit
     *  intent (user opened / swiped to it); the engine never
     *  starts sound on its own after background or focus loss
     *  because the guard pauses and only a play tap resumes. */
    public void load(Uri uri, long startMs,
                     boolean playWhenReady) {
        if (released || uri == null) return;
        videoWidth = 0;
        videoHeight = 0;
        player.setMediaItem(MediaItem.fromUri(uri),
            Math.max(0L, startMs));
        player.setPlayWhenReady(playWhenReady);
        player.prepare();
    }

    public void play() {
        if (!released) player.play();
    }

    public void pause() {
        if (!released) player.pause();
    }

    public boolean isPlaying() {
        return !released && player.isPlaying();
    }

    public boolean playWhenReady() {
        return !released && player.getPlayWhenReady();
    }

    public long positionMs() {
        return released ? 0
            : Math.max(0L, player.getCurrentPosition());
    }

    public long durationMs() {
        if (released) return 0;
        long d = player.getDuration();
        return d == C.TIME_UNSET || d < 0 ? 0 : d;
    }

    public void seekTo(long ms) {
        if (released) return;
        long dur = durationMs();
        long target = Math.max(0L, ms);
        if (dur > 0) target = Math.min(dur, target);
        player.seekTo(target);
    }

    public void seekBy(long deltaMs) {
        seekTo(positionMs() + deltaMs);
    }

    /** Frame step: pause first so the frame holds still. */
    public void frameStep(int direction, int fps) {
        if (released) return;
        player.pause();
        seekTo(Logic.frameStepTarget(positionMs(), fps,
            direction, durationMs()));
    }

    public void setSpeed(float speed) {
        if (!released) player.setPlaybackSpeed(speed);
    }

    public void setMuted(boolean muted) {
        if (!released) player.setVolume(muted ? 0f : 1f);
    }

    public int videoWidth() { return videoWidth; }
    public int videoHeight() { return videoHeight; }

    /** Selectable tracks of one kind, from the real file. */
    public List<TrackChoice> tracks(boolean audio) {
        List<TrackChoice> out = new ArrayList<>();
        if (released) return out;
        int type = audio ? C.TRACK_TYPE_AUDIO : C.TRACK_TYPE_TEXT;
        int n = 0;
        for (Tracks.Group group
                : player.getCurrentTracks().getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                androidx.media3.common.Format f =
                    group.getTrackFormat(i);
                out.add(new TrackChoice(audio,
                    Logic.trackLabel(f.language, f.label, n,
                        audio),
                    group.isTrackSelected(i), group, i));
                n++;
            }
        }
        return out;
    }

    public boolean hasTracks(boolean audio) {
        return tracks(audio).size() > (audio ? 1 : 0);
    }

    /** Pick one track for real, through track selection. */
    public void selectTrack(TrackChoice choice) {
        if (released || choice == null) return;
        int type = choice.audio
            ? C.TRACK_TYPE_AUDIO : C.TRACK_TYPE_TEXT;
        player.setTrackSelectionParameters(
            player.getTrackSelectionParameters().buildUpon()
                .setTrackTypeDisabled(type, false)
                .setOverrideForType(new TrackSelectionOverride(
                    choice.group.getMediaTrackGroup(),
                    choice.trackIndex))
                .build());
    }

    /** Subtitles off, for real. */
    public void disableSubtitles() {
        if (released) return;
        player.setTrackSelectionParameters(
            player.getTrackSelectionParameters().buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build());
    }

    public boolean subtitlesDisabled() {
        return !released && player.getTrackSelectionParameters()
            .disabledTrackTypes.contains(C.TRACK_TYPE_TEXT);
    }

    /** Stop and release exactly once. After this the engine
     *  is dead; the viewer builds a new one next open. */
    public void release() {
        if (released) return;
        released = true;
        listener = null;
        try { player.stop(); } catch (Exception ignored) {}
        try { player.release(); } catch (Exception ignored) {}
    }

    /**
     * Probe real Info facts on a background thread: codec,
     * resolution, fps, bitrate, size, HDR, audio and subtitle
     * track names. Unknown stays empty/0, never invented.
     */
    public static Info probeInfo(Context context, Uri uri,
                                 long knownSizeBytes) {
        Info info = new Info();
        info.sizeBytes = Math.max(0L, knownSizeBytes);
        if (context == null || uri == null) return info;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            info.durationMs = metaLong(r,
                MediaMetadataRetriever.METADATA_KEY_DURATION);
            info.width = (int) metaLong(r,
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            info.height = (int) metaLong(r,
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            int rot = (int) metaLong(r,
                MediaMetadataRetriever
                    .METADATA_KEY_VIDEO_ROTATION);
            if (rot == 90 || rot == 270) {
                int t = info.width;
                info.width = info.height;
                info.height = t;
            }
            info.bitrate = metaLong(r,
                MediaMetadataRetriever.METADATA_KEY_BITRATE);
        } catch (Exception ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            int audioN = 0, textN = 0;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/")
                        && info.codec.isEmpty()) {
                    info.codec = Logic.codecLabel(mime);
                    if (f.containsKey(
                            MediaFormat.KEY_FRAME_RATE)) {
                        info.fps = f.getInteger(
                            MediaFormat.KEY_FRAME_RATE);
                    }
                    int transfer = f.containsKey(
                            MediaFormat.KEY_COLOR_TRANSFER)
                        ? f.getInteger(
                            MediaFormat.KEY_COLOR_TRANSFER) : 0;
                    int standard = f.containsKey(
                            MediaFormat.KEY_COLOR_STANDARD)
                        ? f.getInteger(
                            MediaFormat.KEY_COLOR_STANDARD) : 0;
                    info.hdr = Logic.hdrLabel(transfer, standard);
                    if (info.width <= 0 && f.containsKey(
                            MediaFormat.KEY_WIDTH)) {
                        info.width = f.getInteger(
                            MediaFormat.KEY_WIDTH);
                        info.height = f.getInteger(
                            MediaFormat.KEY_HEIGHT);
                    }
                } else if (mime.startsWith("audio/")) {
                    String lang = f.containsKey(
                            MediaFormat.KEY_LANGUAGE)
                        ? f.getString(MediaFormat.KEY_LANGUAGE)
                        : null;
                    info.audioTracks.add(Logic.trackLabel(
                        lang, Logic.codecLabel(mime), audioN,
                        true));
                    audioN++;
                } else if (mime.startsWith("text/")
                        || mime.contains("subtitle")
                        || mime.contains("tx3g")
                        || mime.contains("vtt")) {
                    String lang = f.containsKey(
                            MediaFormat.KEY_LANGUAGE)
                        ? f.getString(MediaFormat.KEY_LANGUAGE)
                        : null;
                    info.subtitleTracks.add(Logic.trackLabel(
                        lang, null, textN, false));
                    textN++;
                }
            }
        } catch (Exception ignored) {
        } finally {
            try { ex.release(); } catch (Exception ignored) {}
        }
        if (info.sizeBytes <= 0) {
            try (android.database.Cursor c = context
                    .getContentResolver().query(uri,
                        new String[]{android.provider
                            .OpenableColumns.SIZE},
                        null, null, null)) {
                if (c != null && c.moveToFirst()
                        && !c.isNull(0)) {
                    info.sizeBytes = c.getLong(0);
                }
            } catch (Exception ignored) {}
        }
        return info;
    }

    private static long metaLong(MediaMetadataRetriever r,
                                 int key) {
        try {
            String v = r.extractMetadata(key);
            return v == null ? 0 : Long.parseLong(v);
        } catch (Exception e) {
            return 0;
        }
    }
}
