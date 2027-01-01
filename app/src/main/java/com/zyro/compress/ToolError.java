package com.zyro.compress;

import java.util.Locale;

/**
 * Step 28 shared base: one error style for every tool. The
 * user always hears the same shape: which tool failed, the
 * plain reason, and that the original file is safe. Raw
 * exception text, class names and stack traces never reach
 * the screen (they still go to the crash report).
 */
public final class ToolError {
    private ToolError() {}

    /** Plain reason for a failure, from the real cause. */
    public static String reason(Throwable error) {
        if (error == null) return "Something went wrong.";
        String msg = error.getMessage();
        String low = (msg == null ? "" : msg)
            .toLowerCase(Locale.ROOT);
        if (error instanceof OutOfMemoryError
                || low.contains("out of memory")) {
            return "Not enough memory for this file. "
                + "Try a smaller file or lower quality.";
        }
        if (low.contains("no space") || low.contains("enospc")) {
            return "Not enough free space on the phone. "
                + "Free some space and try again.";
        }
        if (low.contains("permission")
                || error instanceof SecurityException) {
            return "Permission was not allowed for this file.";
        }
        if (low.contains("cancel")) {
            return "Cancelled. Nothing was changed.";
        }
        if (low.contains("empty") || low.contains("0 bytes")) {
            return "The output file was empty, so it was "
                + "not saved.";
        }
        if (low.contains("not smaller")
                || low.contains("bigger")) {
            return "The result was not smaller than the "
                + "original, so it was not saved.";
        }
        if (low.contains("unsupported")
                || low.contains("codec")
                || low.contains("format")) {
            return "This file format is not supported "
                + "by this tool.";
        }
        if (low.contains("not found")
                || low.contains("no such file")) {
            return "That file could not be found. "
                + "It may have been moved or deleted.";
        }
        // A short, human message from our own code is kept;
        // anything long or code-like becomes the plain line.
        if (msg != null && msg.length() >= 8
                && msg.length() <= 120
                && !msg.contains("Exception")
                && !msg.contains("com.zyro")
                && !msg.contains("\n")) {
            return msg.endsWith(".") ? msg : msg + ".";
        }
        return "Something went wrong while working "
            + "on this file.";
    }

    /** The one user-facing error line for a tool. */
    public static String userMessage(String toolName,
                                     Throwable error) {
        String name = toolName == null || toolName.trim().isEmpty()
            ? "Tool" : toolName.trim();
        return name + " failed: " + reason(error)
            + " Your original file is safe.";
    }
}
