package com.zyro.compress;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import java.io.File;
import java.util.List;

/**
 * Step 14: To M4A's own high-level engine. Audio in,
 * audio out in M4A / MP3 / WAV / Opus, one file per job
 * (batch is many queue jobs, each verified on its own).
 *
 * - The encode/copy/tag machinery is Step 11's
 *   AudioExtractEngine, reused, never duplicated: AAC
 *   Fast copy into M4A only, WAV Media3 WavMuxer, Opus
 *   MediaCodec + OggMuxer only where an Opus encoder
 *   exists (Android 10 / API 29+ platform encode), MP3
 *   LAME (LGPL, 16 KB aligned). An AAC file is never
 *   named .mp3.
 * - This engine adds what converting needs: probe the
 *   real source track (FLAC, OGG Vorbis/Opus, AMR,
 *   WAV/PCM, MP3, AAC), read title/artist/album/cover
 *   from the source and carry them where the format
 *   allows (WAV cover dropped, said plainly), keep a
 *   low voice-note sample rate honest, and verify the
 *   measured output codec matches the chosen format
 *   before the queue saves it.
 * - Original is never overwritten; output is a new file
 *   the queue saves to Music/ZyroCompress and verifies.
 */
public final class AudioConvertEngine
        implements ToolEngine<AudioConvertEngine.Request,
            AudioConvertEngine.Output> {

    /** Real source facts for one file, probed off-thread. */
    public static final class SourceProbe {
        public final Uri uri;
        public final String name;
        public final long sizeBytes;
        public final long durationMs;
        public final String mime;      // null when unreadable
        public final int sampleRate;
        public final int channels;
        public final int bitrate;      // 0 unknown
        public final String title;
        public final String artist;
        public final boolean hasCover;
        public final String error;     // null when readable

        SourceProbe(Uri uri, String name, long sizeBytes,
                long durationMs, String mime, int sampleRate,
                int channels, int bitrate, String title,
                String artist, boolean hasCover,
                String error) {
            this.uri = uri;
            this.name = name;
            this.sizeBytes = sizeBytes;
            this.durationMs = durationMs;
            this.mime = mime;
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.bitrate = bitrate;
            this.title = title == null ? "" : title;
            this.artist = artist == null ? "" : artist;
            this.hasCover = hasCover;
            this.error = error;
        }

        public boolean readable() {
            return error == null && mime != null
                && durationMs > 0;
        }

        public int sourceKbps() {
            return bitrate > 0 ? bitrate / 1000 : 0;
        }
    }

    public static final class Request {
        public final Store.VideoInfo info;
        public final int format;
        public final int kbps;
        public final boolean copy;
        /** Null keeps the source tag; non-null overrides
         *  (single-file editable fields). */
        public final String titleOverride;
        public final String artistOverride;
        public final File output;

        public Request(Store.VideoInfo info, int format,
                int kbps, boolean copy, String titleOverride,
                String artistOverride, File output) {
            this.info = info;
            this.format = format;
            this.kbps = kbps;
            this.copy = copy;
            this.titleOverride = titleOverride;
            this.artistOverride = artistOverride;
            this.output = output;
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick an audio file first.";
            }
            if (format == Logic.EXTRACT_MP3
                    && !LameMp3.available()) {
                return "MP3 is not available on this phone. "
                    + "Choose M4A, WAV or Opus.";
            }
            if (format == Logic.EXTRACT_OPUS
                    && !AudioExtractEngine
                        .hasOpusEncoder()) {
                return "This phone has no Opus encoder. "
                    + "Choose M4A, WAV or MP3.";
            }
            return null;
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final boolean copied;

        Output(File file, String note, boolean copied) {
            this.file = file;
            this.note = note;
            this.copied = copied;
        }
    }

    private final Context context;
    private volatile boolean cancelled;
    private AudioExtractEngine delegate;

    public AudioConvertEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "toM4a";
    }

    /** Probe one file: track facts + tags + cover presence.
     *  Unreadable files come back named with an error,
     *  never silently skipped (Step 13 rule). */
    public static SourceProbe probeSource(Context context,
            Uri uri) {
        Store.VideoInfo info = Store.videoInfo(context, uri);
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context, uri);
        AudioExtractEngine.Track track = tracks.isEmpty()
            ? null : tracks.get(0);
        String title = "";
        String artist = "";
        boolean hasCover = false;
        MediaMetadataRetriever r =
            new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            title = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_TITLE));
            artist = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ARTIST));
            byte[] art = r.getEmbeddedPicture();
            hasCover = Logic.coverMime(art) != null;
        } catch (Exception ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
        String name = info != null && info.name != null
            ? info.name
            : uri.getLastPathSegment();
        if (info == null || info.durationMs <= 0
                || track == null) {
            return new SourceProbe(uri, name,
                info == null ? 0 : info.sizeBytes,
                info == null ? 0 : info.durationMs,
                null, 0, 0, 0, title, artist, hasCover,
                "Could not read this file. Remove it to "
                    + "convert the rest.");
        }
        return new SourceProbe(uri, name, info.sizeBytes,
            info.durationMs, track.mime, track.sampleRate,
            track.channels,
            track.bitrate > 0 ? track.bitrate : info.bitrate,
            title, artist, hasCover, null);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    /** Source tags + cover bytes, read at job time so a
     *  restored queue job carries the same tags. Shared
     *  with Step 15 AudioSpeedEngine, never duplicated. */
    static final class Tags {
        String title = "";
        String artist = "";
        String album = "";
        byte[] cover;
    }

    private Tags readTags(Uri uri) {
        return readTags(context, uri);
    }

    static Tags readTags(Context context, Uri uri) {
        Tags tags = new Tags();
        MediaMetadataRetriever r =
            new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            tags.title = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_TITLE));
            tags.artist = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ARTIST));
            tags.album = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ALBUM));
            byte[] art = r.getEmbeddedPicture();
            // Only JPEG/PNG covers are written; anything
            // else is dropped and the note says so.
            tags.cover = Logic.coverMime(art) != null
                ? art : null;
            if (art != null && art.length > 0
                    && tags.cover == null) {
                tags.cover = new byte[0]; // present, unusable
            }
        } catch (Exception ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
        return tags;
    }

    @Override public Probe probe(Request input) {
        return new Probe(ToolRegistry.AUDIO,
            input.info.sizeBytes, input.info.durationMs,
            0, 0);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context,
                input.info.uri);
        AudioExtractEngine.Track t = tracks.isEmpty()
            ? null : tracks.get(0);
        long bytes = Logic.extractEstimateBytes(input.format,
            input.copy
                && Logic.extractCopyPossible(input.format,
                    t == null ? null : t.mime),
            input.kbps, input.info.durationMs,
            t == null ? 0 : Logic.convertOutputRate(
                input.format, t.sampleRate),
            t == null ? 0 : t.channels,
            t == null ? 0 : t.bitrate / 1000);
        return bytes > 0
            ? new Estimate(bytes, "estimate")
            : Estimate.unknown("size known after copying");
    }

    @Override public void cancel() {
        cancelled = true;
        AudioExtractEngine d = delegate;
        if (d != null) d.cancel();
    }

    @Override public Verification verify(Request input,
            Output output) {
        long bytes = output.file == null
            ? 0 : output.file.length();
        boolean ok = bytes > 0;
        String note = output.note;
        if (ok) {
            Store.VideoInfo probed = Store.videoInfo(context,
                Uri.fromFile(output.file));
            if (probed == null || probed.durationMs <= 0
                    || probed.audioCodec == null) {
                ok = false;
                note = "Saved audio could not be read back.";
            } else if (!Logic.convertResultCodecOk(
                    input.format, probed.audioCodec)) {
                ok = false;
                note = "Saved audio is "
                    + Logic.audioCodecLabel(probed.audioCodec)
                    + ", not "
                    + Logic.extractFormatName(input.format)
                    + ", so it was not kept.";
            }
        }
        return new Verification(ok, bytes, null, note);
    }

    /** Queue spec for one file of a convert batch. */
    public Engine.JobSpec specFor(Request req,
            long estimateBytes) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = Math.max(0, req.kbps) * 1000;
        spec.volumePercent = 100;
        spec.speed = 1f;
        spec.audioCopy = req.copy;
        spec.convertFormat = req.format;
        spec.convertTitle = req.titleOverride;
        spec.convertArtist = req.artistOverride;
        spec.expectedOutputBytes = Math.max(0, estimateBytes);
        return spec;
    }

    @Override public Output run(Request req,
            Progress progress) throws Exception {
        cancelled = false;
        String err = req.error();
        if (err != null) throw new Exception(err);
        List<AudioExtractEngine.Track> tracks =
            AudioExtractEngine.probeTracks(context,
                req.info.uri);
        if (tracks.isEmpty()) {
            throw new Exception("This file has no audio "
                + "track this phone can read, so it cannot "
                + "be converted.");
        }
        AudioExtractEngine.Track track = tracks.get(0);
        Tags tags = readTags(req.info.uri);
        String title = req.titleOverride != null
            ? req.titleOverride.trim() : tags.title;
        String artist = req.artistOverride != null
            ? req.artistOverride.trim() : tags.artist;
        boolean copy = req.copy
            && Logic.extractCopyPossible(req.format,
                track.mime);
        // Whole file, even a clip under 200 ms: the inner
        // trim floor must not reject a short voice clip.
        long trimEndMs = Math.max(req.info.durationMs, 200);
        AudioExtractEngine.Output out = null;
        int usedKbps = req.kbps;
        String retryNote = "";
        while (true) {
            delegate = new AudioExtractEngine(context);
            try {
                out = delegate.run(
                    new AudioExtractEngine.Request(req.info, 0,
                        req.format, usedKbps, copy, 0,
                        trimEndMs, title, artist,
                        req.output, 0, tags.album,
                        tags.cover != null
                                && tags.cover.length > 0
                            ? tags.cover : null),
                    progress);
                break;
            } catch (Exception e) {
                if (cancelled || (progress != null
                        && progress.isCancelled())) {
                    throw e;
                }
                // Encoder reject at an extreme rate/bitrate
                // (e.g. high kbps on an 8 kHz voice note):
                // retry the next lower chip, said plainly,
                // instead of failing the whole job.
                int lower = copy ? 0 : Logic.convertLowerKbps(
                    req.format, usedKbps,
                    Engine.maxAacBitrate() / 1000);
                if (lower <= 0) {
                    throw new Exception("This phone could "
                        + "not convert this "
                        + Logic.audioCodecLabel(track.mime)
                        + " file. " + e.getMessage());
                }
                retryNote = "This phone refused "
                    + usedKbps + " kbps for this file, so "
                    + lower + " kbps was used. ";
                usedKbps = lower;
            } finally {
                delegate = null;
            }
        }
        StringBuilder note = new StringBuilder();
        note.append(Logic.audioCodecLabel(track.mime))
            .append(" converted to ")
            .append(Logic.extractFormatName(req.format))
            .append(". ");
        if (out.note != null && !out.note.isEmpty()) {
            note.append(out.note).append(" ");
        }
        note.append(retryNote);
        int outRate = Logic.convertOutputRate(req.format,
            track.sampleRate);
        if (track.sampleRate > 48000 && !copy) {
            note.append("Sample rate saved at ")
                .append(outRate / 1000)
                .append(" kHz. ");
        }
        // Tag/cover claim only what read-back proves:
        // writers are best-effort, so verify, never assume.
        Tags back = readTags(Uri.fromFile(req.output));
        boolean tagsExpected = !title.isEmpty()
            || !artist.isEmpty() || !tags.album.isEmpty();
        boolean tagsBack = (!title.isEmpty()
                && title.equals(back.title))
            || (!artist.isEmpty()
                && artist.equals(back.artist))
            || (!tags.album.isEmpty()
                && tags.album.equals(back.album));
        if (tagsExpected && !tagsBack) {
            note.append("Tags could not be written into "
                + "this file; the sound is complete. ");
        }
        if (!tags.album.isEmpty()) {
            note.append("Album tag kept. ");
        }
        if (tags.cover != null && tags.cover.length > 0) {
            if (!Logic.convertCoverKept(req.format)) {
                note.append("Cover art cannot be kept in "
                    + "WAV, so it was not carried over. ");
            } else if (back.cover != null
                    && back.cover.length > 0) {
                note.append("Cover art kept. ");
            } else {
                note.append("Cover art could not be "
                    + "written into this file. ");
            }
        } else if (tags.cover != null) {
            note.append("Cover art was not JPEG or PNG, "
                + "so it was not carried over. ");
        }
        String voice = Logic.convertVoiceNoteText(
            req.format, track.sampleRate);
        if (!voice.isEmpty()) {
            note.append(voice).append(" ");
        }
        if (Logic.convertLosslessSource(track.mime)
                && req.format != Logic.EXTRACT_WAV) {
            note.append("Source was lossless; "
                + Logic.extractFormatName(req.format)
                + " is smaller and lossy. ");
        }
        Output result = new Output(out.file,
            note.toString().trim(), out.copied);
        Verification v = verify(req, result);
        if (!v.ok) {
            //noinspection ResultOfMethodCallIgnored
            req.output.delete();
            throw new Exception(v.note);
        }
        return result;
    }
}
