package com.zyro.compress;

import android.content.Context;

import java.util.List;

/**
 * Step 28 shared base: the one history store every tool
 * writes through. Storage format stays Store's proven JSON
 * (existing history on phones keeps loading); this class is
 * the single door: add one finished job at the top, cap the
 * list, save. No tool hand-rolls load/add/save any more.
 */
public final class HistoryStore {
    private HistoryStore() {}

    public static final int MAX_ENTRIES = 200;

    public static List<Store.HistoryEntry> load(Context context) {
        return Store.loadHistory(context);
    }

    public static void save(Context context,
            List<Store.HistoryEntry> entries) {
        Store.saveHistory(context, entries);
    }

    /** Record one finished job, newest first, capped. */
    public static void add(Context context,
                           Store.HistoryEntry entry) {
        if (context == null || entry == null) return;
        List<Store.HistoryEntry> history = load(context);
        history.add(0, entry);
        while (history.size() > MAX_ENTRIES) {
            history.remove(history.size() - 1);
        }
        save(context, history);
    }
}
