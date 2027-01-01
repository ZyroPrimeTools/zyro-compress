package com.zyro.compress;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Step 19: pure cover/tag container editing. No Android
 * types, so the exact box/frame/page maths is unit
 * tested with synthetic files.
 *
 * M4A: moov/udta/meta/ilst items (covr type 13 JPEG,
 * (c)nam/(c)ART/(c)alb/(c)day/(c)gen text type 1 UTF-8,
 * trkn), other ilst items and boxes preserved byte for
 * byte, stco/co64 shifted when moov precedes mdat.
 * MP3: ID3v2.3 written (TIT2/TPE1/TALB/TYER/TCON/TRCK
 * UTF-16, APIC picture type 3 front cover), unknown
 * frames preserved where safe, audio region copied
 * byte for byte. Opus/Ogg Vorbis: comment packet
 * rewritten (TITLE/ARTIST/ALBUM/DATE/GENRE/
 * TRACKNUMBER/METADATA_BLOCK_PICTURE base64 FLAC
 * picture block), audio pages copied with only page
 * sequence and CRC updated.
 *
 * Every edit returns the SHA-256 of the audio payload
 * region; the engine compares source and output so
 * "audio unchanged" is measured, never claimed.
 * Damaged containers throw a plain message and the
 * original is never touched (output is a new file).
 */
final class CoverTagFormat {
    private CoverTagFormat() {}

    interface Cancel {
        boolean cancelled();
    }

    static final class Tags {
        String title = "";
        String artist = "";
        String album = "";
        String year = "";
        String genre = "";
        String track = "";
        byte[] cover; // null = none
    }

    static final class Result {
        String audioHash = "";
        int preserved;
        int dropped;
        String note = "";
    }

    private static void checkCancel(Cancel cancel)
            throws Exception {
        if (cancel != null && cancel.cancelled()) {
            throw new Exception("Cancelled");
        }
    }

    private static String clean(String v) {
        return v == null ? "" : v.trim();
    }

    static Tags read(File file, int format) throws Exception {
        switch (format) {
            case Logic.COVER_FMT_M4A: return readM4a(file);
            case Logic.COVER_FMT_MP3: return readMp3(file);
            case Logic.COVER_FMT_OPUS:
            case Logic.COVER_FMT_VORBIS:
                return readOgg(file, format);
            default:
                throw new Exception(
                    "Cover and details cannot be saved "
                        + "inside this format. Convert it "
                        + "to M4A or MP3 first.");
        }
    }

    /**
     * Edit tags/cover into a new file. Desired text
     * fields are explicit (empty clears the tag).
     * newCover replaces, removeCover removes, otherwise
     * the existing cover is kept exactly.
     */
    static Result edit(File in, File out, int format,
            Tags desired, byte[] newCover,
            boolean removeCover, Cancel cancel)
            throws Exception {
        switch (format) {
            case Logic.COVER_FMT_M4A:
                return editM4a(in, out, desired, newCover,
                    removeCover, cancel);
            case Logic.COVER_FMT_MP3:
                return editMp3(in, out, desired, newCover,
                    removeCover, cancel);
            case Logic.COVER_FMT_OPUS:
            case Logic.COVER_FMT_VORBIS:
                return editOgg(in, out, format, desired,
                    newCover, removeCover, cancel);
            default:
                throw new Exception(
                    "Cover and details cannot be saved "
                        + "inside this format. Convert it "
                        + "to M4A or MP3 first.");
        }
    }

    /** SHA-256 of the audio payload region only. */
    static String audioHash(File file, int format)
            throws Exception {
        switch (format) {
            case Logic.COVER_FMT_M4A:
                return m4aAudioHash(file);
            case Logic.COVER_FMT_MP3: {
                long start = mp3AudioStart(file);
                return hashRange(file, start,
                    file.length() - start);
            }
            case Logic.COVER_FMT_OPUS:
            case Logic.COVER_FMT_VORBIS:
                return oggAudioHash(file);
            default:
                return "";
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format(
                java.util.Locale.US, "%02x", b & 0xFF));
        }
        return sb.toString();
    }

    private static String hashRange(File file, long start,
            long length) throws Exception {
        MessageDigest md = MessageDigest.getInstance(
            "SHA-256");
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            raf.seek(start);
            byte[] buf = new byte[256 * 1024];
            long left = length;
            while (left > 0) {
                int n = raf.read(buf, 0,
                    (int) Math.min(buf.length, left));
                if (n <= 0) break;
                md.update(buf, 0, n);
                left -= n;
            }
        }
        return hex(md.digest());
    }

    private static void copyRange(RandomAccessFile in,
            FileOutputStream out, long start, long length,
            Cancel cancel) throws Exception {
        in.seek(start);
        byte[] buf = new byte[256 * 1024];
        long left = length;
        while (left > 0) {
            checkCancel(cancel);
            int n = in.read(buf, 0,
                (int) Math.min(buf.length, left));
            if (n <= 0) {
                throw new Exception(
                    "This file is damaged (short read).");
            }
            out.write(buf, 0, n);
            left -= n;
        }
    }

    // -------------------------------------------------- M4A

    private static final class BoxRef {
        final String type;
        final long start;
        final long size;
        final int header;
        BoxRef(String type, long start, long size,
                int header) {
            this.type = type;
            this.start = start;
            this.size = size;
            this.header = header;
        }
    }

    static long readU32(byte[] b, int off) {
        return ((long) (b[off] & 0xFF) << 24)
            | ((b[off + 1] & 0xFF) << 16)
            | ((b[off + 2] & 0xFF) << 8)
            | (b[off + 3] & 0xFF);
    }

    private static long readU64(byte[] b, int off) {
        return (readU32(b, off) << 32) | readU32(b, off + 4);
    }

    private static void writeU32(byte[] b, int off,
            long value) {
        b[off] = (byte) (value >>> 24);
        b[off + 1] = (byte) (value >>> 16);
        b[off + 2] = (byte) (value >>> 8);
        b[off + 3] = (byte) value;
    }

    private static void writeU64(byte[] b, int off,
            long value) {
        writeU32(b, off, value >>> 32);
        writeU32(b, off + 4, value);
    }

    static String boxType(byte[] b, int off) {
        char[] chars = new char[4];
        for (int i = 0; i < 4; i++) {
            chars[i] = (char) (b[off + i] & 0xFF);
        }
        return new String(chars);
    }

    static byte[] buildBox(String type, byte[] payload) {
        byte[] box = new byte[8 + payload.length];
        writeU32(box, 0, box.length);
        for (int i = 0; i < 4; i++) {
            box[4 + i] = (byte) type.charAt(i);
        }
        System.arraycopy(payload, 0, box, 8,
            payload.length);
        return box;
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] part : parts) total += part.length;
        byte[] out = new byte[total];
        int pos = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, out, pos, part.length);
            pos += part.length;
        }
        return out;
    }

    private static int headerOf(byte[] box) {
        return readU32(box, 0) == 1 ? 16 : 8;
    }

    /** Direct children {start,size,header} of a payload
     *  range; malformed children throw, never skipped. */
    private static List<int[]> children(byte[] parent,
            int start, int end) throws Exception {
        List<int[]> out = new ArrayList<>();
        int pos = start;
        while (pos + 8 <= end) {
            long size = readU32(parent, pos);
            int header = 8;
            if (size == 1) {
                if (pos + 16 > end) break;
                size = readU64(parent, pos + 8);
                header = 16;
            } else if (size == 0) {
                size = end - pos;
            }
            if (size < header || pos + size > end) {
                throw new Exception(
                    "This file is damaged (MP4 metadata "
                        + "box structure). Convert it to "
                        + "M4A first.");
            }
            out.add(new int[]{pos, (int) size, header});
            pos += (int) size;
        }
        if (pos != end) {
            throw new Exception(
                "This file is damaged (MP4 metadata "
                    + "box structure). Convert it to "
                    + "M4A first.");
        }
        return out;
    }

    private static int[] findChild(byte[] parent, int start,
            int end, String type) throws Exception {
        for (int[] child : children(parent, start, end)) {
            if (type.equals(boxType(parent, child[0] + 4))) {
                return child;
            }
        }
        return null;
    }

    private static byte[] childBytes(byte[] parent,
            int[] ref) {
        return ref == null ? null
            : Arrays.copyOfRange(parent, ref[0],
                ref[0] + ref[1]);
    }

    /** Rebuild parent without any child of type, then
     *  append newChild when non-null. Other children
     *  stay byte for byte, in order. */
    private static byte[] replaceChild(byte[] parent,
            int prefix, String type, byte[] newChild)
            throws Exception {
        int header = headerOf(parent);
        ByteArrayOutputStream payload =
            new ByteArrayOutputStream();
        payload.write(parent, header, prefix);
        for (int[] child : children(parent,
                header + prefix, parent.length)) {
            if (type.equals(boxType(parent, child[0] + 4))) {
                continue;
            }
            payload.write(parent, child[0], child[1]);
        }
        if (newChild != null) {
            payload.write(newChild, 0, newChild.length);
        }
        return buildBox(boxType(parent, 4),
            payload.toByteArray());
    }

    private static List<BoxRef> topBoxes(
            RandomAccessFile file) throws Exception {
        long length = file.length();
        List<BoxRef> boxes = new ArrayList<>();
        long pos = 0;
        byte[] header = new byte[16];
        while (pos + 8 <= length) {
            file.seek(pos);
            file.readFully(header, 0, 8);
            long size = readU32(header, 0);
            String type = boxType(header, 4);
            int headerSize = 8;
            if (size == 1) {
                file.readFully(header, 8, 8);
                size = readU64(header, 8);
                headerSize = 16;
            } else if (size == 0) {
                size = length - pos;
            }
            if (size < headerSize || pos + size > length) {
                throw new Exception(
                    "This file is damaged (MP4 box "
                        + type + "). Convert it to M4A "
                        + "first.");
            }
            boxes.add(new BoxRef(type, pos, size,
                headerSize));
            pos += size;
        }
        if (boxes.isEmpty() || pos != length) {
            throw new Exception(
                "This file is not a clean M4A/MP4 file. "
                    + "Convert it to M4A first.");
        }
        return boxes;
    }

    private static byte[] readMoov(File file)
            throws Exception {
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            for (BoxRef box : topBoxes(raf)) {
                if ("moof".equals(box.type)) {
                    throw new Exception(
                        "Fragmented MP4 cannot be edited "
                            + "for cover. Convert it to "
                            + "M4A first.");
                }
                if ("moov".equals(box.type)) {
                    if (box.size > 64L * 1024 * 1024) {
                        throw new Exception(
                            "This file's metadata is too "
                                + "large to edit safely.");
                    }
                    byte[] moov = new byte[(int) box.size];
                    raf.seek(box.start);
                    raf.readFully(moov);
                    return moov;
                }
            }
        }
        throw new Exception(
            "This file has no MP4 metadata to edit. "
                + "Convert it to M4A first.");
    }

    /** ilst box bytes inside moov, or null. Throws when
     *  meta uses QuickTime mdta keys (not iTunes ilst),
     *  so we never corrupt that layout. */
    private static byte[] ilstOf(byte[] moov)
            throws Exception {
        int[] udtaRef = findChild(moov, headerOf(moov),
            moov.length, "udta");
        if (udtaRef == null) return null;
        byte[] udta = childBytes(moov, udtaRef);
        int[] metaRef = findChild(udta, headerOf(udta),
            udta.length, "meta");
        if (metaRef == null) return null;
        byte[] meta = childBytes(udta, metaRef);
        int metaStart = headerOf(meta) + 4;
        int[] hdlrRef = findChild(meta, metaStart,
            meta.length, "hdlr");
        if (hdlrRef != null) {
            byte[] hdlr = childBytes(meta, hdlrRef);
            int p = headerOf(hdlr);
            if (hdlr.length >= p + 12) {
                String handler = boxType(hdlr, p + 8);
                if (!"mdir".equals(handler)) {
                    throw new Exception(
                        "This file uses a metadata layout "
                            + "Cover cannot edit safely. "
                            + "Convert it to M4A first.");
                }
            }
        }
        int[] ilstRef = findChild(meta, metaStart,
            meta.length, "ilst");
        return childBytes(meta, ilstRef);
    }

    private static byte[] ilstData(byte[] ilst,
            String type) throws Exception {
        if (ilst == null) return null;
        int[] item = findChild(ilst, headerOf(ilst),
            ilst.length, type);
        if (item == null) return null;
        byte[] itemBox = childBytes(ilst, item);
        int[] data = findChild(itemBox, headerOf(itemBox),
            itemBox.length, "data");
        if (data == null) return null;
        int payload = data[0] + data[2];
        if (data[1] - data[2] < 8) return null;
        return Arrays.copyOfRange(itemBox, payload,
            data[0] + data[1]);
    }

    private static String ilstText(byte[] ilst, String type)
            throws Exception {
        byte[] data = ilstData(ilst, type);
        if (data == null || data.length <= 8) return "";
        long dataType = readU32(data, 0);
        byte[] value = Arrays.copyOfRange(data, 8,
            data.length);
        if (dataType == 2) {
            return clean(new String(value,
                StandardCharsets.UTF_16BE)
                .replace("\u0000", ""));
        }
        return clean(new String(value,
            StandardCharsets.UTF_8).replace("\u0000", ""));
    }

    private static Tags readM4a(File file) throws Exception {
        byte[] moov = readMoov(file);
        byte[] ilst = ilstOf(moov);
        Tags tags = new Tags();
        if (ilst == null) return tags;
        tags.title = ilstText(ilst, "\u00A9nam");
        tags.artist = ilstText(ilst, "\u00A9ART");
        tags.album = ilstText(ilst, "\u00A9alb");
        tags.year = ilstText(ilst, "\u00A9day");
        if (tags.year.length() > 4) {
            tags.year = tags.year.substring(0, 4);
        }
        tags.genre = ilstText(ilst, "\u00A9gen");
        byte[] trkn = ilstData(ilst, "trkn");
        if (trkn != null && trkn.length >= 16) {
            int track = ((trkn[10] & 0xFF) << 8)
                | (trkn[11] & 0xFF);
            int total = ((trkn[12] & 0xFF) << 8)
                | (trkn[13] & 0xFF);
            if (track > 0) {
                tags.track = total > 0
                    ? track + "/" + total
                    : String.valueOf(track);
            }
        }
        byte[] covr = ilstData(ilst, "covr");
        if (covr != null && covr.length > 8) {
            long dataType = readU32(covr, 0);
            if (dataType == 13 || dataType == 14) {
                byte[] image = Arrays.copyOfRange(covr, 8,
                    covr.length);
                tags.cover = Logic.coverMime(image) != null
                    ? image : null;
            }
        }
        return tags;
    }

    private static byte[] ilstTextItem(String type,
            String value) {
        String v = clean(value);
        if (v.isEmpty()) return null;
        byte[] text = v.getBytes(StandardCharsets.UTF_8);
        byte[] payload = new byte[8 + text.length];
        writeU32(payload, 0, 1); // UTF-8
        writeU32(payload, 4, 0); // locale
        System.arraycopy(text, 0, payload, 8, text.length);
        return buildBox(type, buildBox("data", payload));
    }

    private static byte[] ilstTrackItem(String track) {
        String t = clean(track);
        if (t.isEmpty()) return null;
        int number = 0;
        int total = 0;
        try {
            String[] parts = t.split("/", -1);
            number = Integer.parseInt(parts[0].trim());
            if (parts.length > 1) {
                total = Integer.parseInt(parts[1].trim());
            }
        } catch (Exception ignored) {
            return null;
        }
        if (number <= 0) return null;
        byte[] payload = new byte[16];
        writeU32(payload, 0, 0); // implicit type
        writeU32(payload, 4, 0);
        payload[10] = (byte) (number >>> 8);
        payload[11] = (byte) number;
        payload[12] = (byte) (total >>> 8);
        payload[13] = (byte) total;
        return buildBox("trkn", buildBox("data", payload));
    }

    private static byte[] ilstCoverItem(byte[] jpeg) {
        byte[] payload = new byte[8 + jpeg.length];
        writeU32(payload, 0, 13); // JPEG
        writeU32(payload, 4, 0);
        System.arraycopy(jpeg, 0, payload, 8, jpeg.length);
        return buildBox("covr", buildBox("data", payload));
    }

    private static byte[] hdlrBox() {
        byte[] payload = new byte[25];
        payload[8] = 'm'; payload[9] = 'd';
        payload[10] = 'i'; payload[11] = 'r';
        payload[12] = 'a'; payload[13] = 'p';
        payload[14] = 'p'; payload[15] = 'l';
        return buildBox("hdlr", payload);
    }

    private static boolean isContainer(String type) {
        switch (type) {
            case "moov": case "trak": case "mdia":
            case "minf": case "stbl": case "edts":
            case "dinf": case "mvex": case "udta":
                return true;
            default:
                return false;
        }
    }

    private static void adjustChunkOffsets(byte[] moov,
            long delta) throws Exception {
        adjustIn(moov, headerOf(moov), moov.length, delta);
    }

    private static void adjustIn(byte[] box, int start,
            int end, long delta) throws Exception {
        for (int[] child : children(box, start, end)) {
            String type = boxType(box, child[0] + 4);
            int payload = child[0] + child[2];
            int boxEnd = child[0] + child[1];
            if ("stco".equals(type) || "co64".equals(type)) {
                boolean wide = "co64".equals(type);
                if (payload + 8 > boxEnd) {
                    throw new Exception(
                        "This file is damaged (chunk "
                            + "offset table).");
                }
                long count = readU32(box, payload + 4);
                int entry = wide ? 8 : 4;
                if (payload + 8 + count * entry > boxEnd) {
                    throw new Exception(
                        "This file is damaged (chunk "
                            + "offset table).");
                }
                for (int i = 0; i < count; i++) {
                    int at = payload + 8 + i * entry;
                    long value = (wide
                        ? readU64(box, at)
                        : readU32(box, at)) + delta;
                    if (value < 0 || (!wide
                            && value > 0xFFFFFFFFL)) {
                        throw new Exception(
                            "Chunk offsets overflow after "
                                + "cover change; convert "
                                + "the file first.");
                    }
                    if (wide) writeU64(box, at, value);
                    else writeU32(box, at, value);
                }
            } else if (isContainer(type)) {
                adjustIn(box, payload, boxEnd, delta);
            } else if ("meta".equals(type)) {
                adjustIn(box, payload + 4, boxEnd, delta);
            }
        }
    }

    private static String m4aAudioHash(File file)
            throws Exception {
        MessageDigest md = MessageDigest.getInstance(
            "SHA-256");
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            boolean any = false;
            for (BoxRef box : topBoxes(raf)) {
                if (!"mdat".equals(box.type)) continue;
                any = true;
                raf.seek(box.start + box.header);
                byte[] buf = new byte[256 * 1024];
                long left = box.size - box.header;
                while (left > 0) {
                    int n = raf.read(buf, 0, (int) Math.min(
                        buf.length, left));
                    if (n <= 0) break;
                    md.update(buf, 0, n);
                    left -= n;
                }
            }
            if (!any) {
                throw new Exception(
                    "This file has no audio data. "
                        + "Convert it to M4A first.");
            }
        }
        return hex(md.digest());
    }

    private static Result editM4a(File in, File out,
            Tags desired, byte[] newCover,
            boolean removeCover, Cancel cancel)
            throws Exception {
        Tags existing = readM4a(in);
        Result result = new Result();
        try (RandomAccessFile raf =
                new RandomAccessFile(in, "r")) {
            List<BoxRef> boxes = topBoxes(raf);
            BoxRef moov = null;
            BoxRef firstMdat = null;
            int mdatCount = 0;
            for (BoxRef box : boxes) {
                if ("moof".equals(box.type)) {
                    throw new Exception(
                        "Fragmented MP4 cannot be edited "
                            + "for cover. Convert it to "
                            + "M4A first.");
                }
                if ("moov".equals(box.type)) moov = box;
                if ("mdat".equals(box.type)) {
                    if (firstMdat == null) firstMdat = box;
                    mdatCount++;
                }
            }
            if (moov == null || firstMdat == null) {
                throw new Exception(
                    "This file has no MP4 metadata to "
                        + "edit. Convert it to M4A first.");
            }
            if (mdatCount > 1
                    && moov.start > firstMdat.start) {
                throw new Exception(
                    "This MP4 layout cannot be edited "
                        + "for cover. Convert it to M4A "
                        + "first.");
            }
            if (moov.size > 64L * 1024 * 1024) {
                throw new Exception(
                    "This file's metadata is too large "
                        + "to edit safely.");
            }
            byte[] moovBytes = new byte[(int) moov.size];
            raf.seek(moov.start);
            raf.readFully(moovBytes);
            byte[] newMoov = buildMoov(moovBytes, desired,
                newCover, removeCover, existing, result);
            long delta = newMoov.length - moov.size;
            if (delta != 0 && moov.start < firstMdat.start) {
                adjustChunkOffsets(newMoov, delta);
            }
            try (FileOutputStream fos =
                    new FileOutputStream(out)) {
                for (BoxRef box : boxes) {
                    checkCancel(cancel);
                    if (box == moov) {
                        fos.write(newMoov);
                    } else {
                        copyRange(raf, fos, box.start,
                            box.size, cancel);
                    }
                }
            }
        }
        result.audioHash = m4aAudioHash(out);
        return result;
    }

    private static byte[] buildMoov(byte[] moov,
            Tags desired, byte[] newCover,
            boolean removeCover, Tags existing,
            Result result) throws Exception {
        int[] udtaRef = findChild(moov, headerOf(moov),
            moov.length, "udta");
        byte[] udta = udtaRef == null
            ? buildBox("udta", new byte[0])
            : childBytes(moov, udtaRef);
        int[] metaRef = findChild(udta, headerOf(udta),
            udta.length, "meta");
        byte[] meta = metaRef == null
            ? buildBox("meta",
                concat(new byte[4], hdlrBox()))
            : childBytes(udta, metaRef);
        // Refuse QuickTime mdta layout before touching it.
        ilstOf(moov);
        int metaStart = headerOf(meta) + 4;
        int[] ilstRef = findChild(meta, metaStart,
            meta.length, "ilst");
        byte[] ilst = ilstRef == null
            ? buildBox("ilst", new byte[0])
            : childBytes(meta, ilstRef);
        if (ilstRef != null) {
            for (int[] child : children(ilst,
                    headerOf(ilst), ilst.length)) {
                String type = boxType(ilst, child[0] + 4);
                if (!isManagedIlst(type)) result.preserved++;
            }
        }
        ilst = replaceChild(ilst, 0, "\u00A9nam",
            ilstTextItem("\u00A9nam", desired.title));
        ilst = replaceChild(ilst, 0, "\u00A9ART",
            ilstTextItem("\u00A9ART", desired.artist));
        ilst = replaceChild(ilst, 0, "\u00A9alb",
            ilstTextItem("\u00A9alb", desired.album));
        ilst = replaceChild(ilst, 0, "\u00A9day",
            ilstTextItem("\u00A9day", desired.year));
        ilst = replaceChild(ilst, 0, "\u00A9gen",
            ilstTextItem("\u00A9gen", desired.genre));
        ilst = replaceChild(ilst, 0, "trkn",
            ilstTrackItem(desired.track));
        if (newCover != null) {
            ilst = replaceChild(ilst, 0, "covr",
                ilstCoverItem(newCover));
        } else if (removeCover) {
            ilst = replaceChild(ilst, 0, "covr", null);
        }
        if (findChild(meta, metaStart, meta.length, "hdlr")
                == null) {
            byte[] kids = Arrays.copyOfRange(meta,
                metaStart, meta.length);
            meta = buildBox("meta",
                concat(new byte[4], hdlrBox(), kids));
        }
        meta = replaceChild(meta, 4, "ilst", ilst);
        udta = replaceChild(udta, 0, "meta", meta);
        return replaceChild(moov, 0, "udta", udta);
    }

    private static boolean isManagedIlst(String type) {
        return "\u00A9nam".equals(type)
            || "\u00A9ART".equals(type)
            || "\u00A9alb".equals(type)
            || "\u00A9day".equals(type)
            || "\u00A9gen".equals(type)
            || "trkn".equals(type)
            || "covr".equals(type);
    }

    // -------------------------------------------------- MP3

    private static final class Id3Head {
        int version; // 2, 3 or 4; 0 = none
        int flags;
        long tagEnd; // first audio byte
        int frameStart;
    }

    private static Id3Head id3Head(File file)
            throws Exception {
        Id3Head head = new Id3Head();
        byte[] first = new byte[10];
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            if (raf.length() < 10) {
                throw new Exception(
                    "This MP3 file is damaged (too "
                        + "short).");
            }
            raf.readFully(first);
        }
        if (first[0] != 'I' || first[1] != 'D'
                || first[2] != '3') {
            head.version = 0;
            head.tagEnd = 0;
            head.frameStart = 0;
            boolean sync = (first[0] & 0xFF) == 0xFF
                && (first[1] & 0xE0) == 0xE0;
            if (!sync) {
                throw new Exception(
                    "This file is not a readable MP3. "
                        + "Convert it to MP3 or M4A "
                        + "first.");
            }
            return head;
        }
        head.version = first[3] & 0xFF;
        head.flags = first[5] & 0xFF;
        if (head.version < 2 || head.version > 4) {
            throw new Exception(
                "This MP3 tag version cannot be edited "
                    + "safely. Convert it to MP3 or M4A "
                    + "first.");
        }
        if ((head.flags & 0x80) != 0) {
            throw new Exception(
                "This MP3 tag uses unsynchronisation "
                    + "and cannot be edited safely. "
                    + "Convert it to MP3 or M4A first.");
        }
        int size = Logic.id3Synchsafe(first, 6);
        if (size < 0 || 10L + size > file.length()) {
            throw new Exception(
                "This MP3 file is damaged (tag size).");
        }
        head.tagEnd = 10L + size;
        head.frameStart = 10;
        if ((head.flags & 0x40) != 0 && head.version >= 3) {
            byte[] ext = new byte[4];
            try (RandomAccessFile raf =
                    new RandomAccessFile(file, "r")) {
                raf.seek(10);
                raf.readFully(ext);
            }
            if (head.version == 3) {
                long extSize = readU32(ext, 0);
                head.frameStart = (int) (14 + extSize);
            } else {
                int extSize = Logic.id3Synchsafe(ext, 0);
                if (extSize < 6) {
                    throw new Exception(
                        "This MP3 file is damaged "
                            + "(extended header).");
                }
                head.frameStart = 10 + extSize;
            }
            if (head.frameStart > head.tagEnd) {
                throw new Exception(
                    "This MP3 file is damaged "
                        + "(extended header).");
            }
        }
        if (head.version == 4 && (head.flags & 0x10) != 0) {
            head.tagEnd += 10; // footer
            if (head.tagEnd > file.length()) {
                throw new Exception(
                    "This MP3 file is damaged (footer).");
            }
        }
        return head;
    }

    private static long mp3AudioStart(File file)
            throws Exception {
        return id3Head(file).tagEnd;
    }

    private static final class Id3Frame {
        String id;
        byte[] payload;
        int flags;
    }

    private static List<Id3Frame> id3Frames(File file,
            Id3Head head) throws Exception {
        List<Id3Frame> frames = new ArrayList<>();
        if (head.version == 0) return frames;
        long tagBodyEnd = head.tagEnd
            - ((head.version == 4
                && (head.flags & 0x10) != 0) ? 10 : 0);
        int bodyLen = (int) (tagBodyEnd - head.frameStart);
        if (bodyLen < 0 || bodyLen > 64 * 1024 * 1024) {
            throw new Exception(
                "This MP3 tag is too large to edit "
                    + "safely.");
        }
        byte[] body = new byte[bodyLen];
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            raf.seek(head.frameStart);
            raf.readFully(body);
        }
        int pos = 0;
        while (true) {
            if (head.version == 2) {
                if (pos + 6 > body.length) break;
                if (body[pos] == 0) break; // padding
                String id = new String(body, pos, 3,
                    StandardCharsets.US_ASCII);
                int size = ((body[pos + 3] & 0xFF) << 16)
                    | ((body[pos + 4] & 0xFF) << 8)
                    | (body[pos + 5] & 0xFF);
                if (size < 0 || pos + 6 + size > body.length) {
                    throw new Exception(
                        "This MP3 file is damaged "
                            + "(tag frame " + id + ").");
                }
                Id3Frame frame = new Id3Frame();
                frame.id = id;
                frame.payload = Arrays.copyOfRange(body,
                    pos + 6, pos + 6 + size);
                frames.add(frame);
                pos += 6 + size;
            } else {
                if (pos + 10 > body.length) break;
                if (body[pos] == 0) break;
                String id = new String(body, pos, 4,
                    StandardCharsets.US_ASCII);
                int size = head.version == 4
                    ? Logic.id3Synchsafe(body, pos + 4)
                    : (int) readU32(body, pos + 4);
                if (size < 0
                        || pos + 10 + size > body.length) {
                    throw new Exception(
                        "This MP3 file is damaged "
                            + "(tag frame " + id + ").");
                }
                Id3Frame frame = new Id3Frame();
                frame.id = id;
                frame.flags = ((body[pos + 8] & 0xFF) << 8)
                    | (body[pos + 9] & 0xFF);
                frame.payload = Arrays.copyOfRange(body,
                    pos + 10, pos + 10 + size);
                frames.add(frame);
                pos += 10 + size;
            }
        }
        return frames;
    }

    private static String decodeId3Text(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return "";
        }
        int enc = payload[0] & 0xFF;
        byte[] text = Arrays.copyOfRange(payload, 1,
            payload.length);
        String value;
        switch (enc) {
            case 1:
                value = new String(text,
                    StandardCharsets.UTF_16);
                break;
            case 2:
                value = new String(text,
                    StandardCharsets.UTF_16BE);
                break;
            case 3:
                value = new String(text,
                    StandardCharsets.UTF_8);
                break;
            default:
                value = new String(text,
                    StandardCharsets.ISO_8859_1);
                break;
        }
        return clean(value.replace("\u0000", ", ")
            .replaceAll(",\\s*$", ""));
    }

    private static byte[] apicImage(byte[] payload) {
        if (payload == null || payload.length < 4) {
            return null;
        }
        int enc = payload[0] & 0xFF;
        int pos = 1;
        while (pos < payload.length && payload[pos] != 0) {
            pos++;
        }
        if (pos + 2 > payload.length) return null;
        pos++; // mime NUL
        if (pos >= payload.length) return null;
        pos++; // picture type
        if (enc == 1 || enc == 2) {
            boolean found = false;
            while (pos + 1 < payload.length) {
                if (payload[pos] == 0
                        && payload[pos + 1] == 0) {
                    pos += 2;
                    found = true;
                    break;
                }
                pos += 2;
            }
            if (!found) return null;
        } else {
            while (pos < payload.length
                    && payload[pos] != 0) {
                pos++;
            }
            if (pos >= payload.length) return null;
            pos++;
        }
        if (pos >= payload.length) return null;
        byte[] image = Arrays.copyOfRange(payload, pos,
            payload.length);
        return Logic.coverMime(image) != null
            ? image : null;
    }

    private static Tags readMp3(File file) throws Exception {
        Id3Head head = id3Head(file);
        Tags tags = new Tags();
        for (Id3Frame frame : id3Frames(file, head)) {
            switch (frame.id) {
                case "TIT2": case "TT2":
                    tags.title = decodeId3Text(frame.payload);
                    break;
                case "TPE1": case "TP1":
                    tags.artist = decodeId3Text(frame.payload);
                    break;
                case "TALB": case "TAL":
                    tags.album = decodeId3Text(frame.payload);
                    break;
                case "TYER": case "TDRC": case "TYE": {
                    String year = decodeId3Text(frame.payload);
                    tags.year = year.length() > 4
                        ? year.substring(0, 4) : year;
                    break;
                }
                case "TCON": case "TCO":
                    tags.genre = decodeId3Text(frame.payload);
                    break;
                case "TRCK": case "TRK":
                    tags.track = decodeId3Text(frame.payload);
                    break;
                case "APIC":
                    if (tags.cover == null) {
                        tags.cover = apicImage(frame.payload);
                    }
                    break;
                case "PIC": {
                    // v2.2: enc, 3-char format, type, desc
                    byte[] p = frame.payload;
                    if (p.length > 5 && tags.cover == null) {
                        byte[] rebuilt = new byte[
                            p.length - 2];
                        rebuilt[0] = p[0];
                        byte[] mime = ("JPG".equals(
                            new String(p, 1, 3,
                                StandardCharsets.US_ASCII))
                            ? "image/jpeg" : "image/png")
                            .getBytes(
                                StandardCharsets.US_ASCII);
                        byte[] full = new byte[1 + mime.length
                            + 1 + (p.length - 4)];
                        full[0] = p[0];
                        System.arraycopy(mime, 0, full, 1,
                            mime.length);
                        System.arraycopy(p, 4, full,
                            2 + mime.length, p.length - 4);
                        tags.cover = apicImage(full);
                    }
                    break;
                }
                default:
                    break;
            }
        }
        return tags;
    }

    private static boolean isManagedId3(String id) {
        switch (id) {
            case "TIT2": case "TPE1": case "TALB":
            case "TYER": case "TDRC": case "TCON":
            case "TRCK": case "APIC":
            case "TT2": case "TP1": case "TAL":
            case "TYE": case "TCO": case "TRK":
            case "PIC":
                return true;
            default:
                return false;
        }
    }

    private static void writeId3Text(
            ByteArrayOutputStream out, String id,
            String value) {
        String v = clean(value);
        if (v.isEmpty()) return;
        byte[] text = v.getBytes(StandardCharsets.UTF_16);
        writeFrameHead(out, id, text.length + 1);
        out.write(1); // UTF-16 with BOM
        out.write(text, 0, text.length);
    }

    private static void writeFrameHead(
            ByteArrayOutputStream out, String id, int size) {
        byte[] idBytes = id.getBytes(
            StandardCharsets.US_ASCII);
        out.write(idBytes, 0, 4);
        out.write((size >>> 24) & 0xFF);
        out.write((size >>> 16) & 0xFF);
        out.write((size >>> 8) & 0xFF);
        out.write(size & 0xFF);
        out.write(0);
        out.write(0);
    }

    private static Result editMp3(File in, File out,
            Tags desired, byte[] newCover,
            boolean removeCover, Cancel cancel)
            throws Exception {
        Id3Head head = id3Head(in);
        Tags existing = readMp3(in);
        Result result = new Result();
        ByteArrayOutputStream frames =
            new ByteArrayOutputStream();
        writeId3Text(frames, "TIT2", desired.title);
        writeId3Text(frames, "TPE1", desired.artist);
        writeId3Text(frames, "TALB", desired.album);
        writeId3Text(frames, "TYER", desired.year);
        writeId3Text(frames, "TCON", desired.genre);
        writeId3Text(frames, "TRCK", desired.track);
        byte[] cover = newCover != null ? newCover
            : removeCover ? null : existing.cover;
        if (cover != null) {
            String mime = Logic.coverMime(cover);
            if (mime != null) {
                byte[] mimeBytes = mime.getBytes(
                    StandardCharsets.US_ASCII);
                int size = 1 + mimeBytes.length + 1 + 1 + 1
                    + cover.length;
                writeFrameHead(frames, "APIC", size);
                frames.write(0);
                frames.write(mimeBytes, 0, mimeBytes.length);
                frames.write(0);
                frames.write(3); // front cover
                frames.write(0);
                frames.write(cover, 0, cover.length);
            }
        }
        for (Id3Frame frame : id3Frames(in, head)) {
            if (isManagedId3(frame.id)) continue;
            if (head.version == 2
                    || frame.id.length() != 4
                    || (frame.flags & 0x0C00) != 0) {
                // v2.2 unknown, compressed or encrypted
                // frames cannot be carried honestly.
                result.dropped++;
                continue;
            }
            if (frame.id.startsWith("T")
                    && !"TXXX".equals(frame.id)) {
                String value = decodeId3Text(frame.payload);
                if (!value.isEmpty()) {
                    writeId3Text(frames, frame.id, value);
                    result.preserved++;
                }
                continue;
            }
            if (frame.payload.length > 0
                    && (frame.payload[0] & 0xFF) == 3
                    && ("TXXX".equals(frame.id)
                        || "COMM".equals(frame.id)
                        || "USLT".equals(frame.id)
                        || "WXXX".equals(frame.id))) {
                // UTF-8 structured text is v2.4-only;
                // dropping is stated, never silent.
                result.dropped++;
                continue;
            }
            writeFrameHead(frames, frame.id,
                frame.payload.length);
            frames.write(frame.payload, 0,
                frame.payload.length);
            result.preserved++;
        }
        byte[] body = frames.toByteArray();
        ByteArrayOutputStream tag =
            new ByteArrayOutputStream();
        tag.write('I'); tag.write('D'); tag.write('3');
        tag.write(3); tag.write(0); tag.write(0);
        Logic.writeId3Synchsafe(tag, body.length);
        tag.write(body, 0, body.length);
        try (RandomAccessFile raf =
                new RandomAccessFile(in, "r");
             FileOutputStream fos =
                new FileOutputStream(out)) {
            fos.write(tag.toByteArray());
            copyRange(raf, fos, head.tagEnd,
                in.length() - head.tagEnd, cancel);
        }
        if (hasId3v1(in)) {
            result.note = "The old ID3v1 tag at the end "
                + "of the file was left as it was. ";
        }
        result.audioHash = audioHash(out,
            Logic.COVER_FMT_MP3);
        return result;
    }

    private static boolean hasId3v1(File file) {
        if (file.length() < 128) return false;
        byte[] tail = new byte[3];
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            raf.seek(file.length() - 128);
            raf.readFully(tail);
        } catch (Exception e) {
            return false;
        }
        return tail[0] == 'T' && tail[1] == 'A'
            && tail[2] == 'G';
    }

    // -------------------------------------------------- Ogg

    private static final class OggPage {
        long start;
        int headerLen;
        int payloadLen;
        int flags;
        long granule;
        int serial;
        int seq;
        int[] segments;
        int totalLen() { return headerLen + payloadLen; }
    }

    private static List<OggPage> oggPages(File file,
            boolean validateCrc) throws Exception {
        List<OggPage> pages = new ArrayList<>();
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            long length = raf.length();
            long pos = 0;
            byte[] head = new byte[27];
            while (pos + 27 <= length) {
                raf.seek(pos);
                raf.readFully(head);
                if (head[0] != 'O' || head[1] != 'g'
                        || head[2] != 'g' || head[3] != 'S') {
                    throw new Exception(
                        "This Ogg file is damaged (page "
                            + "header). Convert it to M4A "
                            + "or MP3 first.");
                }
                if (head[4] != 0) {
                    throw new Exception(
                        "This Ogg file version cannot be "
                            + "edited. Convert it first.");
                }
                OggPage page = new OggPage();
                page.start = pos;
                page.flags = head[5] & 0xFF;
                page.granule = readLe64(head, 6);
                page.serial = (int) readLe32(head, 14);
                page.seq = (int) readLe32(head, 18);
                int segCount = head[26] & 0xFF;
                byte[] segs = new byte[segCount];
                raf.readFully(segs);
                page.segments = new int[segCount];
                int payload = 0;
                for (int i = 0; i < segCount; i++) {
                    page.segments[i] = segs[i] & 0xFF;
                    payload += page.segments[i];
                }
                page.headerLen = 27 + segCount;
                page.payloadLen = payload;
                if (pos + page.totalLen() > length) {
                    throw new Exception(
                        "This Ogg file is damaged "
                            + "(truncated page).");
                }
                if (validateCrc) {
                    byte[] whole = new byte[page.totalLen()];
                    raf.seek(pos);
                    raf.readFully(whole);
                    int stored = (int) readLe32(whole, 22);
                    whole[22] = 0; whole[23] = 0;
                    whole[24] = 0; whole[25] = 0;
                    if (Logic.oggCrc32(whole, 0,
                            whole.length) != stored) {
                        throw new Exception(
                            "This Ogg file is damaged "
                                + "(page checksum). "
                                + "Convert it first.");
                    }
                }
                pages.add(page);
                pos += page.totalLen();
            }
            if (pages.isEmpty() || pos != length) {
                throw new Exception(
                    "This Ogg file is damaged (trailing "
                        + "bytes). Convert it first.");
            }
        }
        int serial = pages.get(0).serial;
        for (int i = 0; i < pages.size(); i++) {
            OggPage page = pages.get(i);
            if (page.serial != serial) {
                throw new Exception(
                    "Chained Ogg files cannot be edited "
                        + "for cover. Convert it first.");
            }
            if (page.seq != i) {
                throw new Exception(
                    "This Ogg file is damaged (page "
                        + "sequence). Convert it first.");
            }
        }
        return pages;
    }

    private static long readLe32(byte[] b, int off) {
        return (b[off] & 0xFFL)
            | ((b[off + 1] & 0xFFL) << 8)
            | ((b[off + 2] & 0xFFL) << 16)
            | ((b[off + 3] & 0xFFL) << 24);
    }

    private static long readLe64(byte[] b, int off) {
        return readLe32(b, off)
            | (readLe32(b, off + 4) << 32);
    }

    private static void writeLe32(byte[] b, int off,
            long value) {
        b[off] = (byte) value;
        b[off + 1] = (byte) (value >>> 8);
        b[off + 2] = (byte) (value >>> 16);
        b[off + 3] = (byte) (value >>> 24);
    }

    private static void writeLe64(byte[] b, int off,
            long value) {
        writeLe32(b, off, value);
        writeLe32(b, off + 4, value >>> 32);
    }

    /** First two packets + where audio begins.
     *  headerPages = pages consumed by id+comment;
     *  leftover = complete audio packets sharing the
     *  last header page (may be empty). */
    private static final class OggHead {
        byte[] idPacket;
        byte[] commentPacket;
        int headerPages;
        List<byte[]> leftover = new ArrayList<>();
        long leftoverGranule;
    }

    private static OggHead oggHead(File file,
            List<OggPage> pages) throws Exception {
        OggHead head = new OggHead();
        List<byte[]> packets = new ArrayList<>();
        ByteArrayOutputStream current =
            new ByteArrayOutputStream();
        boolean inPacket = false;
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            for (int pi = 0; pi < pages.size(); pi++) {
                OggPage page = pages.get(pi);
                byte[] payload = new byte[page.payloadLen];
                raf.seek(page.start + page.headerLen);
                raf.readFully(payload);
                int off = 0;
                for (int seg : page.segments) {
                    current.write(payload, off, seg);
                    off += seg;
                    inPacket = true;
                    if (seg < 255) {
                        packets.add(current.toByteArray());
                        current.reset();
                        inPacket = false;
                        if (packets.size() == 2) {
                            head.idPacket = packets.get(0);
                            head.commentPacket =
                                packets.get(1);
                            head.headerPages = pi + 1;
                            head.leftoverGranule =
                                page.granule;
                            // Remaining segments on this
                            // page: complete packets only.
                            int segIndex = indexOfSegment(
                                page, off);
                            ByteArrayOutputStream rest =
                                new ByteArrayOutputStream();
                            for (int si = segIndex;
                                    si < page.segments.length;
                                    si++) {
                                int s = page.segments[si];
                                rest.write(payload, off, s);
                                off += s;
                                if (s < 255) {
                                    head.leftover.add(
                                        rest.toByteArray());
                                    rest.reset();
                                }
                            }
                            if (rest.size() > 0) {
                                throw new Exception(
                                    "This Ogg layout cannot "
                                        + "be edited for "
                                        + "cover. Convert it "
                                        + "to M4A or MP3 "
                                        + "first.");
                            }
                            return head;
                        }
                    }
                }
                if (pi > 64 && packets.size() < 2) {
                    throw new Exception(
                        "This Ogg file is damaged "
                            + "(header packets).");
                }
            }
        }
        throw new Exception(
            "This Ogg file is damaged (no comment "
                + "packet). Convert it first.");
    }

    private static int indexOfSegment(OggPage page,
            int payloadOff) {
        int off = 0;
        for (int i = 0; i < page.segments.length; i++) {
            if (off == payloadOff) return i;
            off += page.segments[i];
        }
        return page.segments.length;
    }

    private static final class VorbisComments {
        String vendor = "";
        List<String> comments = new ArrayList<>();
    }

    private static VorbisComments parseComments(
            byte[] packet, int format) throws Exception {
        int pos;
        if (format == Logic.COVER_FMT_OPUS) {
            if (packet.length < 8 || !"OpusTags".equals(
                    new String(packet, 0, 8,
                        StandardCharsets.US_ASCII))) {
                throw new Exception(
                    "This Opus file is damaged (tags).");
            }
            pos = 8;
        } else {
            if (packet.length < 7 || packet[0] != 3
                    || !"vorbis".equals(new String(packet,
                        1, 6, StandardCharsets.US_ASCII))) {
                throw new Exception(
                    "This Ogg file is damaged (tags).");
            }
            pos = 7;
        }
        VorbisComments out = new VorbisComments();
        if (pos + 4 > packet.length) {
            throw new Exception(
                "This Ogg file is damaged (tags).");
        }
        long vendorLen = readLe32(packet, pos); pos += 4;
        if (vendorLen < 0
                || pos + vendorLen + 4 > packet.length) {
            throw new Exception(
                "This Ogg file is damaged (tags).");
        }
        out.vendor = new String(packet, pos,
            (int) vendorLen, StandardCharsets.UTF_8);
        pos += (int) vendorLen;
        long count = readLe32(packet, pos); pos += 4;
        if (count < 0 || count > 10000) {
            throw new Exception(
                "This Ogg file is damaged (tags).");
        }
        for (int i = 0; i < count; i++) {
            if (pos + 4 > packet.length) {
                throw new Exception(
                    "This Ogg file is damaged (tags).");
            }
            long len = readLe32(packet, pos); pos += 4;
            if (len < 0 || pos + len > packet.length) {
                throw new Exception(
                    "This Ogg file is damaged (tags).");
            }
            out.comments.add(new String(packet, pos,
                (int) len, StandardCharsets.UTF_8));
            pos += (int) len;
        }
        return out;
    }

    private static byte[] buildCommentPacket(int format,
            VorbisComments comments) {
        ByteArrayOutputStream out =
            new ByteArrayOutputStream();
        if (format == Logic.COVER_FMT_OPUS) {
            byte[] magic = "OpusTags".getBytes(
                StandardCharsets.US_ASCII);
            out.write(magic, 0, magic.length);
        } else {
            out.write(3);
            byte[] magic = "vorbis".getBytes(
                StandardCharsets.US_ASCII);
            out.write(magic, 0, magic.length);
        }
        byte[] vendor = comments.vendor.getBytes(
            StandardCharsets.UTF_8);
        writeLe32To(out, vendor.length);
        out.write(vendor, 0, vendor.length);
        writeLe32To(out, comments.comments.size());
        for (String comment : comments.comments) {
            byte[] bytes = comment.getBytes(
                StandardCharsets.UTF_8);
            writeLe32To(out, bytes.length);
            out.write(bytes, 0, bytes.length);
        }
        if (format == Logic.COVER_FMT_VORBIS) {
            out.write(1); // framing bit
        }
        return out.toByteArray();
    }

    private static void writeLe32To(
            ByteArrayOutputStream out, long value) {
        out.write((int) value & 0xFF);
        out.write((int) (value >>> 8) & 0xFF);
        out.write((int) (value >>> 16) & 0xFF);
        out.write((int) (value >>> 24) & 0xFF);
    }

    private static Tags readOgg(File file, int format)
            throws Exception {
        List<OggPage> pages = oggPages(file, false);
        OggHead head = oggHead(file, pages);
        VorbisComments comments = parseComments(
            head.commentPacket, format);
        Tags tags = new Tags();
        for (String comment : comments.comments) {
            int eq = comment.indexOf('=');
            if (eq <= 0) continue;
            String key = comment.substring(0, eq)
                .toUpperCase(java.util.Locale.US);
            String value = comment.substring(eq + 1);
            switch (key) {
                case "TITLE": tags.title = clean(value); break;
                case "ARTIST":
                    tags.artist = clean(value); break;
                case "ALBUM": tags.album = clean(value); break;
                case "DATE": {
                    String year = clean(value);
                    tags.year = year.length() > 4
                        ? year.substring(0, 4) : year;
                    break;
                }
                case "GENRE": tags.genre = clean(value); break;
                case "TRACKNUMBER":
                    tags.track = clean(value); break;
                case "METADATA_BLOCK_PICTURE":
                    if (tags.cover == null) {
                        byte[] block = base64Decode(
                            value.trim());
                        tags.cover = block == null ? null
                            : Logic.flacPictureImage(block);
                    }
                    break;
                default: break;
            }
        }
        return tags;
    }

    private static boolean isManagedComment(String key) {
        switch (key) {
            case "TITLE": case "ARTIST": case "ALBUM":
            case "DATE": case "GENRE":
            case "TRACKNUMBER":
            case "METADATA_BLOCK_PICTURE":
                return true;
            default:
                return false;
        }
    }

    private static byte[] oggPageBytes(int flags,
            long granule, int serial, int seq,
            List<byte[]> packets) {
        // Lacing: 255-byte segments, packet ends with a
        // segment < 255 (extra 0 when multiple of 255).
        List<Integer> segs = new ArrayList<>();
        int payloadLen = 0;
        for (byte[] packet : packets) {
            int left = packet.length;
            while (left >= 255) {
                segs.add(255);
                left -= 255;
            }
            segs.add(left);
            payloadLen += packet.length;
        }
        byte[] page = new byte[27 + segs.size()
            + payloadLen];
        page[0] = 'O'; page[1] = 'g';
        page[2] = 'g'; page[3] = 'S';
        page[4] = 0;
        page[5] = (byte) flags;
        writeLe64(page, 6, granule);
        writeLe32(page, 14, serial);
        writeLe32(page, 18, seq);
        page[26] = (byte) segs.size();
        for (int i = 0; i < segs.size(); i++) {
            page[27 + i] = (byte) (int) segs.get(i);
        }
        int off = 27 + segs.size();
        for (byte[] packet : packets) {
            System.arraycopy(packet, 0, page, off,
                packet.length);
            off += packet.length;
        }
        int crc = Logic.oggCrc32(page, 0, page.length);
        writeLe32(page, 22, crc);
        return page;
    }

    /** Split one packet into pages (max 255 segments
     *  each), continuation flags set honestly. */
    private static List<byte[]> packetPages(byte[] packet,
            long granule, int serial, int firstSeq,
            int firstFlags) {
        List<byte[]> pages = new ArrayList<>();
        List<Integer> segs = new ArrayList<>();
        int left = packet.length;
        while (left >= 255) {
            segs.add(255);
            left -= 255;
        }
        segs.add(left);
        int segPos = 0;
        int bytePos = 0;
        int seq = firstSeq;
        while (segPos < segs.size()) {
            int take = Math.min(255, segs.size() - segPos);
            int payload = 0;
            for (int i = 0; i < take; i++) {
                payload += segs.get(segPos + i);
            }
            byte[] page = new byte[27 + take + payload];
            page[0] = 'O'; page[1] = 'g';
            page[2] = 'g'; page[3] = 'S';
            int flags = pages.isEmpty() ? firstFlags : 0x01;
            page[5] = (byte) flags;
            boolean last = segPos + take >= segs.size();
            writeLe64(page, 6, last ? granule : -1L);
            writeLe32(page, 14, serial);
            writeLe32(page, 18, seq++);
            page[26] = (byte) take;
            for (int i = 0; i < take; i++) {
                page[27 + i] = (byte) (int) segs.get(
                    segPos + i);
            }
            System.arraycopy(packet, bytePos, page,
                27 + take, payload);
            int crc = Logic.oggCrc32(page, 0, page.length);
            writeLe32(page, 22, crc);
            pages.add(page);
            segPos += take;
            bytePos += payload;
        }
        return pages;
    }

    private static String oggAudioHash(File file)
            throws Exception {
        List<OggPage> pages = oggPages(file, false);
        OggHead head = oggHead(file, pages);
        MessageDigest md = MessageDigest.getInstance(
            "SHA-256");
        for (byte[] packet : head.leftover) {
            md.update(packet);
        }
        try (RandomAccessFile raf =
                new RandomAccessFile(file, "r")) {
            byte[] buf = new byte[256 * 1024];
            for (int i = head.headerPages;
                    i < pages.size(); i++) {
                OggPage page = pages.get(i);
                raf.seek(page.start + page.headerLen);
                int left = page.payloadLen;
                while (left > 0) {
                    int n = raf.read(buf, 0,
                        Math.min(buf.length, left));
                    if (n <= 0) break;
                    md.update(buf, 0, n);
                    left -= n;
                }
            }
        }
        return hex(md.digest());
    }

    private static Result editOgg(File in, File out,
            int format, Tags desired, byte[] newCover,
            boolean removeCover, Cancel cancel)
            throws Exception {
        List<OggPage> pages = oggPages(in, true);
        OggHead head = oggHead(in, pages);
        Tags existing = readOgg(in, format);
        VorbisComments comments = parseComments(
            head.commentPacket, format);
        Result result = new Result();
        List<String> kept = new ArrayList<>();
        for (String comment : comments.comments) {
            int eq = comment.indexOf('=');
            String key = eq > 0 ? comment.substring(0, eq)
                .toUpperCase(java.util.Locale.US) : "";
            if (isManagedComment(key)) continue;
            kept.add(comment);
            result.preserved++;
        }
        comments.comments = kept;
        addComment(comments, "TITLE", desired.title);
        addComment(comments, "ARTIST", desired.artist);
        addComment(comments, "ALBUM", desired.album);
        addComment(comments, "DATE", desired.year);
        addComment(comments, "GENRE", desired.genre);
        addComment(comments, "TRACKNUMBER", desired.track);
        byte[] cover = newCover != null ? newCover
            : removeCover ? null : existing.cover;
        if (cover != null) {
            String mime = Logic.coverMime(cover);
            if (mime != null) {
                int[] dims = imageDims(cover);
                byte[] block = flacBlock(mime, cover,
                    dims[0], dims[1]);
                comments.comments.add(
                    "METADATA_BLOCK_PICTURE="
                        + base64Encode(block));
            }
        }
        byte[] commentPacket = buildCommentPacket(format,
            comments);
        int serial = pages.get(0).serial;
        int seq = 0;
        try (RandomAccessFile raf =
                new RandomAccessFile(in, "r");
             FileOutputStream fos =
                new FileOutputStream(out)) {
            // BOS id page: original bytes, sequence 0.
            OggPage first = pages.get(0);
            copyRange(raf, fos, first.start,
                first.totalLen(), cancel);
            seq = 1;
            for (byte[] page : packetPages(commentPacket, 0,
                    serial, seq, 0)) {
                fos.write(page);
                seq++;
            }
            if (!head.leftover.isEmpty()) {
                fos.write(oggPageBytes(0,
                    head.leftoverGranule, serial, seq,
                    head.leftover));
                seq++;
            }
            for (int i = head.headerPages;
                    i < pages.size(); i++) {
                checkCancel(cancel);
                OggPage page = pages.get(i);
                byte[] whole = new byte[page.totalLen()];
                raf.seek(page.start);
                raf.readFully(whole);
                writeLe32(whole, 18, seq++);
                whole[22] = 0; whole[23] = 0;
                whole[24] = 0; whole[25] = 0;
                int crc = Logic.oggCrc32(whole, 0,
                    whole.length);
                writeLe32(whole, 22, crc);
                fos.write(whole);
            }
        }
        result.audioHash = oggAudioHash(out);
        return result;
    }

    private static void addComment(VorbisComments comments,
            String key, String value) {
        String v = clean(value);
        if (!v.isEmpty()) {
            comments.comments.add(key + "=" + v);
        }
    }

    private static byte[] flacBlock(String mime,
            byte[] image, int width, int height) {
        ByteArrayOutputStream out =
            new ByteArrayOutputStream();
        byte[] mimeBytes = mime.getBytes(
            StandardCharsets.US_ASCII);
        writeBe32To(out, 3); // front cover
        writeBe32To(out, mimeBytes.length);
        out.write(mimeBytes, 0, mimeBytes.length);
        writeBe32To(out, 0); // description
        writeBe32To(out, width);
        writeBe32To(out, height);
        writeBe32To(out, 24); // colour depth
        writeBe32To(out, 0);
        writeBe32To(out, image.length);
        out.write(image, 0, image.length);
        return out.toByteArray();
    }

    private static void writeBe32To(
            ByteArrayOutputStream out, int value) {
        out.write((value >>> 24) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    /** JPEG/PNG dimensions from headers, {0,0} unknown. */
    static int[] imageDims(byte[] image) {
        if (image == null) return new int[]{0, 0};
        if (image.length >= 24
                && (image[0] & 0xFF) == 0x89
                && image[1] == 'P') {
            int w = (int) readU32(image, 16);
            int h = (int) readU32(image, 20);
            return new int[]{w, h};
        }
        if (image.length >= 4
                && (image[0] & 0xFF) == 0xFF
                && (image[1] & 0xFF) == 0xD8) {
            int pos = 2;
            while (pos + 9 < image.length) {
                if ((image[pos] & 0xFF) != 0xFF) break;
                int marker = image[pos + 1] & 0xFF;
                int len = ((image[pos + 2] & 0xFF) << 8)
                    | (image[pos + 3] & 0xFF);
                if (marker >= 0xC0 && marker <= 0xCF
                        && marker != 0xC4 && marker != 0xC8
                        && marker != 0xCC) {
                    int h = ((image[pos + 5] & 0xFF) << 8)
                        | (image[pos + 6] & 0xFF);
                    int w = ((image[pos + 7] & 0xFF) << 8)
                        | (image[pos + 8] & 0xFF);
                    return new int[]{w, h};
                }
                if (len < 2) break;
                pos += 2 + len;
            }
        }
        return new int[]{0, 0};
    }

    // ------------------------------------------------ base64

    private static final char[] B64 =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            .toCharArray();

    static String base64Encode(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < data.length; i += 3) {
            int b0 = data[i] & 0xFF;
            int b1 = i + 1 < data.length
                ? data[i + 1] & 0xFF : 0;
            int b2 = i + 2 < data.length
                ? data[i + 2] & 0xFF : 0;
            sb.append(B64[b0 >>> 2]);
            sb.append(B64[((b0 & 3) << 4) | (b1 >>> 4)]);
            sb.append(i + 1 < data.length
                ? B64[((b1 & 15) << 2) | (b2 >>> 6)] : '=');
            sb.append(i + 2 < data.length
                ? B64[b2 & 63] : '=');
        }
        return sb.toString();
    }

    static byte[] base64Decode(String text) {
        if (text == null) return null;
        ByteArrayOutputStream out =
            new ByteArrayOutputStream();
        int acc = 0;
        int bits = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '=' || Character.isWhitespace(c)) {
                continue;
            }
            int value;
            if (c >= 'A' && c <= 'Z') value = c - 'A';
            else if (c >= 'a' && c <= 'z') {
                value = c - 'a' + 26;
            } else if (c >= '0' && c <= '9') {
                value = c - '0' + 52;
            } else if (c == '+') value = 62;
            else if (c == '/') value = 63;
            else return null;
            acc = (acc << 6) | value;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out.write((acc >>> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }
}
