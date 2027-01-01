package com.zyro.compress;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 30: the Audio Player's own high-level engine, on
 * Media3 ExoPlayer 1.11.2 stable (official current method;
 * 1.12 is release candidate only, never shipped here).
 *
 * The whole queue is one ExoPlayer playlist, so track
 * changes are gapless (the next file is prepared before the
 * current one ends), shuffle is a real shuffle order and
 * repeat off/all/one are the player's own modes. One engine
 * instance per player screen, released exactly once on
 * close. Pitch-corrected speed, plain-language errors.
 *
 * Audio focus and headphone-unplug stay with the one
 * Ui.PlaybackGuard (Step 28), exactly as in the Step 29
 * Video Player: it pauses on call / other app / unplug and
 * NEVER auto-resumes, which is the owner rule. ExoPlayer's
 * own focus handling would resume by itself after a
 * transient loss, so handleAudioFocus and
 * handleAudioBecomingNoisy are off here and the guard is
 * the single authority for every sound in the app.
 * Playback starts only on explicit user intent (opening a
 * track, tapping play/next/previous/a queue row).
 */
public final class AudioPlayerEngine {

    public interface Listener {
        void onBuffering(boolean buffering);
        void onPlayingChanged(boolean playing);
        /** Current item changed. auto = the playlist moved
         *  by itself (gapless end of track). */
        void onTrackChanged(int index, boolean auto);
        /** Playlist finished with repeat off. */
        void onEnded();
        void onError(String plainText);
    }

    /** Real file facts for the Info panel, probed from the
     *  file itself, never guessed. Empty/0 means unknown. */
    public static final class Info {
        public String codec = "";
        public long bitrate, sizeBytes, durationMs;
        public int sampleRate, channels;
    }

    private final ExoPlayer player;
    private Listener listener;
    private boolean released = false;

    public AudioPlayerEngine(Context context) {
        AudioAttributes attrs = new AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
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
            @Override public void onMediaItemTransition(
                    MediaItem item, int reason) {
                if (listener == null || released) return;
                listener.onTrackChanged(
                    player.getCurrentMediaItemIndex(),
                    reason == Player
                        .MEDIA_ITEM_TRANSITION_REASON_AUTO);
            }
            @Override public void onPlayerError(
                    PlaybackException error) {
                if (listener != null) {
                    listener.onError(
                        Logic.audioPlayerErrorText(
                            error == null ? 0
                                : error.errorCode));
                }
            }
        });
    }

    public void setListener(Listener l) { listener = l; }

    /** Load the whole queue as one playlist for gapless
     *  playback. playWhenReady is the caller's explicit
     *  intent (the user opened this track); the engine
     *  never starts sound on its own after background or
     *  focus loss because the guard pauses and only a
     *  play tap resumes. */
    public void setQueue(List<Uri> uris, int startIndex,
                         boolean playWhenReady) {
        if (released || uris == null || uris.isEmpty()) return;
        List<MediaItem> items = new ArrayList<>(uris.size());
        for (Uri uri : uris) {
            items.add(MediaItem.fromUri(uri));
        }
        int start = Math.max(0,
            Math.min(startIndex, items.size() - 1));
        player.setMediaItems(items, start, 0L);
        player.setPlayWhenReady(playWhenReady);
        player.prepare();
    }

    /** Jump to a queue row. Keeps the playlist (and its
     *  gapless next) intact, unlike rebuilding the player. */
    public void seekToItem(int index, long positionMs,
                           boolean playWhenReady) {
        if (released) return;
        player.seekTo(index, Math.max(0L, positionMs));
        player.setPlayWhenReady(playWhenReady);
        if (player.getPlaybackState() == Player.STATE_IDLE
                || player.getPlaybackState()
                    == Player.STATE_ENDED) {
            player.prepare();
        }
    }

    public void play() {
        if (released) return;
        if (player.getPlaybackState() == Player.STATE_ENDED) {
            player.seekTo(0L);
        }
        player.play();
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

    public boolean isBuffering() {
        return !released && player.getPlaybackState()
            == Player.STATE_BUFFERING;
    }

    public int currentIndex() {
        return released ? 0
            : player.getCurrentMediaItemIndex();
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

    /** Next in playlist/shuffle order. False at the end
     *  with repeat off, so the UI can say "Last track." */
    public boolean next() {
        if (released || !player.hasNextMediaItem()) {
            return false;
        }
        player.seekToNextMediaItem();
        player.setPlayWhenReady(true);
        return true;
    }

    public boolean hasNext() {
        return !released && player.hasNextMediaItem();
    }

    /** Previous in playlist/shuffle order. */
    public boolean previous() {
        if (released || !player.hasPreviousMediaItem()) {
            return false;
        }
        player.seekToPreviousMediaItem();
        player.setPlayWhenReady(true);
        return true;
    }

    public boolean hasPrevious() {
        return !released && player.hasPreviousMediaItem();
    }

    /** Drag-reorder one queue row inside the live playlist;
     *  playback of the current track is not interrupted. */
    public void moveItem(int from, int to) {
        if (!released && from != to) {
            player.moveMediaItem(from, to);
        }
    }

    /** Repeat 0 off / 1 all / 2 one, the app's own modes. */
    public void setRepeatMode(int mode) {
        if (released) return;
        player.setRepeatMode(mode == 1
            ? Player.REPEAT_MODE_ALL
            : mode == 2 ? Player.REPEAT_MODE_ONE
            : Player.REPEAT_MODE_OFF);
    }

    public void setShuffle(boolean on) {
        if (!released) player.setShuffleModeEnabled(on);
    }

    public void setSpeed(float speed) {
        if (!released) player.setPlaybackSpeed(speed);
    }

    public void setVolume(float volume) {
        if (!released) {
            player.setVolume(
                Math.max(0f, Math.min(1f, volume)));
        }
    }

    /** Stop and release exactly once. After this the engine
     *  is dead; the player screen builds a new one next
     *  open. */
    public void release() {
        if (released) return;
        released = true;
        listener = null;
        try { player.stop(); } catch (Exception ignored) {}
        try { player.release(); } catch (Exception ignored) {}
    }

    /**
     * Probe real Info facts on a background thread: codec,
     * bitrate, sample rate, channels, size, duration.
     * Unknown stays empty/0, never invented.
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
            info.bitrate = metaLong(r,
                MediaMetadataRetriever.METADATA_KEY_BITRATE);
        } catch (Exception ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null
                        || !mime.startsWith("audio/")) {
                    continue;
                }
                info.codec = Logic.codecLabel(mime);
                if (f.containsKey(
                        MediaFormat.KEY_SAMPLE_RATE)) {
                    info.sampleRate = f.getInteger(
                        MediaFormat.KEY_SAMPLE_RATE);
                }
                if (f.containsKey(
                        MediaFormat.KEY_CHANNEL_COUNT)) {
                    info.channels = f.getInteger(
                        MediaFormat.KEY_CHANNEL_COUNT);
                }
                if (info.bitrate <= 0 && f.containsKey(
                        MediaFormat.KEY_BIT_RATE)) {
                    info.bitrate = f.getInteger(
                        MediaFormat.KEY_BIT_RATE);
                }
                if (info.durationMs <= 0 && f.containsKey(
                        MediaFormat.KEY_DURATION)) {
                    info.durationMs =
                        f.getLong(MediaFormat.KEY_DURATION)
                            / 1000;
                }
                break;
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
