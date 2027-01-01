package com.zyro.compress;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Step 19: Cover's own high-level engine.
 *
 * Cover plus title/artist/album/year/genre/track,
 * edited inside the file itself: M4A covr/ilst, MP3
 * ID3 APIC, Opus/Ogg Vorbis METADATA_BLOCK_PICTURE.
 * Direct formats are never re-encoded; the audio
 * payload hash before and after must match and the
 * saved tags/cover are read back before success is
 * reported. Other formats convert first in the same
 * job (Step 14 AudioConvertEngine to M4A or MP3, the
 * re-encode stated plainly), then the same tag edit
 * and read-back verify run on the converted file.
 * Queue/notification/SaveVerify/result/Output are the
 * shared ones; 100% only after the saved file is
 * measured. Original is never overwritten.
 */
public final class CoverTagEngine
        implements ToolEngine<CoverTagEngine.Request,
            CoverTagEngine.Output> {

    /** What the screen shows before any work. */
    public static final class ProbeData {
        public final int format;
        public final CoverTagFormat.Tags tags;
        public final String error;

        ProbeData(int format, CoverTagFormat.Tags tags,
                String error) {
            this.format = format;
            this.tags = tags;
            this.error = error;
        }
    }

    public static final class Request {
        public final Store.VideoInfo info;
        public final int format;
        /** -1 direct edit; else EXTRACT_M4A/MP3. */
        public final int convertFormat;
        /** Staged square JPEG, null = keep cover. */
        public final String coverPath;
        public final boolean removeCover;
        public final String title;
        public final String artist;
        public final String album;
        public final String year;
        public final String genre;
        public final String track;
        public final int kbps;
        public final File output;

        public Request(Store.VideoInfo info, int format,
                int convertFormat, String coverPath,
                boolean removeCover, String title,
                String artist, String album, String year,
                String genre, String track, int kbps,
                File output) {
            this.info = info;
            this.format = format;
            this.convertFormat = convertFormat;
            this.coverPath = coverPath;
            this.removeCover = removeCover;
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.year = year;
            this.genre = genre;
            this.track = track;
            this.kbps = kbps;
            this.output = output;
        }

        public boolean converting() {
            return convertFormat >= 0;
        }

        public int outFormat() {
            if (convertFormat == Logic.EXTRACT_MP3) {
                return Logic.COVER_FMT_MP3;
            }
            if (convertFormat >= 0) {
                return Logic.COVER_FMT_M4A;
            }
            return format;
        }

        public long coverBytes() {
            if (coverPath == null) return 0;
            File f = new File(coverPath);
            return f.isFile() ? f.length() : 0;
        }

        public long estimateBytes(long oldCoverBytes) {
            return Logic.coverEstimateBytes(
                info == null ? 0 : info.sizeBytes,
                oldCoverBytes, coverBytes(), converting(),
                kbps, info == null ? 0 : info.durationMs);
        }

        public String error() {
            if (info == null || info.uri == null) {
                return "Pick an audio file first.";
            }
            if (!converting()
                    && Logic.coverNeedsConversion(format)) {
                return "This format needs converting "
                    + "first. Choose M4A or MP3.";
            }
            if (coverPath != null
                    && !new File(coverPath).isFile()) {
                return "The chosen picture is no longer "
                    + "available. Choose it again.";
            }
            String yearError = Logic.coverYearError(year);
            if (yearError != null) return yearError;
            return Logic.coverTrackError(track);
        }

        CoverTagFormat.Tags desiredTags() {
            CoverTagFormat.Tags tags =
                new CoverTagFormat.Tags();
            tags.title = title == null ? "" : title.trim();
            tags.artist = artist == null ? ""
                : artist.trim();
            tags.album = album == null ? "" : album.trim();
            tags.year = year == null ? "" : year.trim();
            tags.genre = genre == null ? "" : genre.trim();
            tags.track = track == null ? "" : track.trim();
            return tags;
        }
    }

    public static final class Output {
        public final File file;
        public final String note;
        public final boolean audioUnchanged;

        Output(File file, String note,
                boolean audioUnchanged) {
            this.file = file;
            this.note = note == null ? "" : note;
            this.audioUnchanged = audioUnchanged;
        }
    }

    private final Context context;
    private final AtomicBoolean cancelled =
        new AtomicBoolean(false);
    private AudioConvertEngine delegate;

    public CoverTagEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String toolId() {
        return "cover";
    }

    @Override public Probe probe(Request input) {
        Store.VideoInfo info = input == null ? null
            : input.info;
        if (info == null) {
            return new Probe(ToolRegistry.AUDIO, 0, 0, 0, 0);
        }
        return new Probe(ToolRegistry.AUDIO, info.sizeBytes,
            info.durationMs, 0, 0);
    }

    @Override public Estimate estimate(Request input,
            Probe probe) {
        if (input == null || input.info == null) {
            return Estimate.unknown("No audio loaded.");
        }
        long est = input.estimateBytes(0);
        if (est <= 0) {
            return Estimate.unknown(
                "Size estimate unknown.");
        }
        return new Estimate(est, "About "
            + Logic.formatBytes(est) + " estimated.");
    }

    @Override public void cancel() {
        cancelled.set(true);
        if (delegate != null) delegate.cancel();
    }

    /** Queue spec: cover path + tags ride the spec so
     *  persistence restores the same job. The staged
     *  JPEG lives in app-private files, never in the
     *  queue record itself. */
    public static Engine.JobSpec specFor(Request req) {
        Engine.JobSpec spec = new Engine.JobSpec();
        spec.input = req.info.uri;
        spec.removeVideo = true;
        spec.mute = false;
        spec.videoBitrate = 0;
        spec.audioBitrate = Math.max(0, req.kbps) * 1000;
        spec.volumePercent = 100;
        spec.speed = 1f;
        spec.coverTag = true;
        spec.coverFormat = req.format;
        spec.coverConvertFormat = req.convertFormat;
        spec.coverImagePath = req.coverPath;
        spec.coverRemove = req.removeCover;
        spec.coverTitle = req.title;
        spec.coverArtist = req.artist;
        spec.coverAlbum = req.album;
        spec.coverYear = req.year;
        spec.coverGenre = req.genre;
        spec.coverTrack = req.track;
        spec.expectedOutputBytes =
            Math.max(0, req.estimateBytes(0));
        return spec;
    }

    /** Format from magic bytes + current tags/cover
     *  for the screen. Background only. */
    public static ProbeData probeSource(Context context,
            Store.VideoInfo info) {
        CoverTagFormat.Tags tags =
            new CoverTagFormat.Tags();
        if (info == null || info.uri == null) {
            return new ProbeData(
                Logic.COVER_FMT_UNKNOWN, tags,
                "Pick an audio file first.");
        }
        byte[] head = new byte[65536];
        int headLen = 0;
        try (InputStream in = context.getContentResolver()
                .openInputStream(info.uri)) {
            if (in != null) {
                int n;
                while (headLen < head.length
                        && (n = in.read(head, headLen,
                            head.length - headLen)) > 0) {
                    headLen += n;
                }
            }
        } catch (Exception ignored) {}
        byte[] magic = Arrays.copyOf(head, headLen);
        int format = Logic.coverFormatFromMagic(magic,
            info.name);
        MediaMetadataRetriever r =
            new MediaMetadataRetriever();
        try {
            r.setDataSource(context, info.uri);
            tags.title = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_TITLE));
            tags.artist = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ARTIST));
            tags.album = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_ALBUM));
            tags.year = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_YEAR));
            if (tags.year.length() > 4) {
                tags.year = tags.year.substring(0, 4);
            }
            tags.genre = clean(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_GENRE));
            tags.track = clean(r.extractMetadata(
                MediaMetadataRetriever
                    .METADATA_KEY_CD_TRACK_NUMBER));
            byte[] art = r.getEmbeddedPicture();
            tags.cover = Logic.coverMime(art) != null
                ? art : null;
        } catch (Exception ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
        String error = null;
        if (info.durationMs <= 0
                || info.audioCodec == null) {
            error = "This file has no audio track this "
                + "phone can read.";
        } else if (info.width > 0 && info.height > 0) {
            error = "This is a video file. Use Video to "
                + "Audio first, then add the cover.";
        }
        return new ProbeData(format, tags, error);
    }

    private static String clean(String v) {
        return v == null ? "" : v.trim();
    }

    @Override public Output run(Request req,
            Progress progress) throws Exception {
        String error = req.error();
        if (error != null) throw new Exception(error);
        File dir = req.output.getAbsoluteFile()
            .getParentFile();
        File staged = new File(dir, "cover_src_"
            + System.currentTimeMillis() + ".tmp");
        File converted = new File(dir, "cover_conv_"
            + System.currentTimeMillis() + "."
            + Logic.coverExtension(req.format,
                req.convertFormat));
        try {
            byte[] newCover = null;
            if (req.coverPath != null) {
                newCover = java.nio.file.Files.readAllBytes(
                    new File(req.coverPath).toPath());
                if (!"image/jpeg".equals(
                        Logic.coverMime(newCover))) {
                    throw new Exception(
                        "The chosen picture could not be "
                            + "prepared. Choose it again.");
                }
            }
            File source;
            String convertNote = "";
            if (req.converting()) {
                progress.onProgress(5,
                    "Converting to " + Logic
                        .extractFormatName(
                            req.convertFormat));
                delegate = new AudioConvertEngine(context);
                AudioConvertEngine.Output done =
                    delegate.run(
                        new AudioConvertEngine.Request(
                            req.info, req.convertFormat,
                            req.kbps, false, null, null,
                            converted),
                        new Progress() {
                            @Override public void onProgress(
                                    int percent,
                                    String stage) {
                                progress.onProgress(
                                    5 + percent * 55 / 100,
                                    stage);
                            }
                            @Override
                            public boolean isCancelled() {
                                return cancelled.get()
                                    || progress
                                        .isCancelled();
                            }
                        });
                if (converted.length() <= 0) {
                    throw new Exception(
                        "Conversion produced no file.");
                }
                convertNote = "Converted to " + Logic
                    .extractFormatName(req.convertFormat)
                    + " first (audio re-encoded once). "
                    + done.note + " ";
                source = converted;
            } else {
                progress.onProgress(5, "Reading audio");
                stageSource(req, staged, progress);
                source = staged;
            }
            int outFormat = req.outFormat();
            String hashBefore = CoverTagFormat.audioHash(
                source, outFormat);
            progress.onProgress(65, "Saving cover");
            CoverTagFormat.Result result =
                CoverTagFormat.edit(source, req.output,
                    outFormat, req.desiredTags(), newCover,
                    req.removeCover,
                    () -> cancelled.get()
                        || progress.isCancelled());
            progress.onProgress(90, "Checking saved file");
            verifySaved(req, newCover, hashBefore, result);
            String note = convertNote + result.note
                + verifyNote(req, result);
            progress.onProgress(99, "Cover saved");
            return new Output(req.output, note,
                !req.converting());
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            req.output.delete();
            throw e;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            staged.delete();
            //noinspection ResultOfMethodCallIgnored
            converted.delete();
        }
    }

    private void stageSource(Request req, File staged,
            Progress progress) throws Exception {
        long total = req.info.sizeBytes;
        long copied = 0;
        try (InputStream in = context.getContentResolver()
                .openInputStream(req.info.uri);
             FileOutputStream out =
                new FileOutputStream(staged)) {
            if (in == null) {
                throw new Exception(
                    "Could not open audio file.");
            }
            byte[] buf = new byte[256 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancelled.get()
                        || progress.isCancelled()) {
                    throw new Exception("Cancelled");
                }
                out.write(buf, 0, n);
                copied += n;
                if (total > 0) {
                    progress.onProgress(5 + (int) Math.min(
                        55, copied * 55 / total),
                        "Reading audio");
                }
            }
        }
        if (staged.length() <= 0) {
            throw new Exception(
                "Could not read that audio file.");
        }
    }

    /** Read-back proof: tags, cover and audio payload
     *  of the finished file must match the plan. */
    private void verifySaved(Request req, byte[] newCover,
            String hashBefore,
            CoverTagFormat.Result result)
            throws Exception {
        int outFormat = req.outFormat();
        if (!hashBefore.equals(result.audioHash)) {
            throw new Exception(
                "Audio changed during cover save; "
                    + "nothing was saved.");
        }
        CoverTagFormat.Tags saved = CoverTagFormat.read(
            req.output, outFormat);
        CoverTagFormat.Tags want = req.desiredTags();
        if (!want.title.equals(saved.title)
                || !want.artist.equals(saved.artist)
                || !want.album.equals(saved.album)
                || !want.year.equals(saved.year)
                || !want.genre.equals(saved.genre)
                || !trackMatches(want.track, saved.track)) {
            throw new Exception(
                "Saved details could not be verified; "
                    + "nothing was saved.");
        }
        if (newCover != null) {
            if (!Arrays.equals(newCover, saved.cover)) {
                throw new Exception(
                    "Saved cover could not be verified; "
                        + "nothing was saved.");
            }
        } else if (req.removeCover
                && saved.cover != null) {
            throw new Exception(
                "Cover removal could not be verified; "
                    + "nothing was saved.");
        }
        Store.VideoInfo outInfo = Store.videoInfo(context,
            Uri.fromFile(req.output));
        if (outInfo == null || outInfo.durationMs <= 0
                || outInfo.audioCodec == null) {
            throw new Exception(
                "Saved file no longer reads as audio; "
                    + "nothing was saved.");
        }
        long drift = Math.abs(outInfo.durationMs
            - req.info.durationMs);
        if (req.info.durationMs > 0
                && drift > Math.max(2000,
                    req.info.durationMs / 50)) {
            throw new Exception(
                "Saved length does not match the "
                    + "original; nothing was saved.");
        }
    }

    private static boolean trackMatches(String want,
            String saved) {
        String w = want == null ? "" : want.trim();
        String s = saved == null ? "" : saved.trim();
        if (w.equals(s)) return true;
        // "03" saved reads back as "3".
        try {
            String[] wp = w.split("/", -1);
            String[] sp = s.split("/", -1);
            if (wp.length != sp.length) return false;
            for (int i = 0; i < wp.length; i++) {
                if (Integer.parseInt(wp[i].trim())
                        != Integer.parseInt(sp[i].trim())) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String verifyNote(Request req,
            CoverTagFormat.Result result) {
        StringBuilder note = new StringBuilder();
        if (req.coverPath != null) {
            note.append("New cover saved and read back. ");
        } else if (req.removeCover) {
            note.append("Cover removed and verified. ");
        } else {
            note.append("Cover kept. ");
        }
        note.append("Title, artist, album, year, genre "
            + "and track read back from the saved file. ");
        if (!req.converting()) {
            note.append("Audio was not re-encoded and "
                + "its payload is unchanged (checked). ");
        }
        if (result.preserved > 0) {
            note.append(result.preserved
                + " other tag(s) kept. ");
        }
        if (result.dropped > 0) {
            note.append(result.dropped
                + " old tag(s) could not be carried "
                + "safely and were dropped. ");
        }
        note.append("Saved in Music/ZyroCompress. "
            + "Original is never overwritten.");
        return note.toString();
    }

    @Override public Verification verify(Request input,
            Output output) throws Exception {
        if (output == null || output.file == null
                || output.file.length() <= 0) {
            return new Verification(false, 0, null,
                "No output file.");
        }
        CoverTagFormat.Tags saved = CoverTagFormat.read(
            output.file, input.outFormat());
        CoverTagFormat.Tags want = input.desiredTags();
        boolean ok = want.title.equals(saved.title)
            && want.artist.equals(saved.artist);
        return new Verification(ok, output.file.length(),
            null, output.note);
    }
}
