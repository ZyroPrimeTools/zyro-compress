package com.zyro.compress;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 28 shared base: the one job queue. FIFO, thread-safe,
 * capped, so every tool's jobs wait and run in the order the
 * user queued them and the queue can never grow without
 * bound. It is a List so existing queue screens (Activity,
 * notifications) keep reading it the same way; new engine
 * code uses offer()/poll() queue words.
 */
public final class JobQueue<T> extends AbstractList<T> {
    private final ArrayList<T> items = new ArrayList<>();
    private final int capacity;

    public JobQueue(int capacity) {
        this.capacity = Math.max(1, capacity);
    }

    public int capacity() { return capacity; }

    public synchronized boolean isFull() {
        return items.size() >= capacity;
    }

    /** Queue at the back. False when full: caller tells the
     *  user honestly instead of silently dropping the job. */
    public synchronized boolean offer(T item) {
        if (item == null || items.size() >= capacity) {
            return false;
        }
        items.add(item);
        modCount++;
        return true;
    }

    /** Take the next job from the front, or null when empty. */
    public synchronized T poll() {
        if (items.isEmpty()) return null;
        T item = items.remove(0);
        modCount++;
        return item;
    }

    public synchronized T peek() {
        return items.isEmpty() ? null : items.get(0);
    }

    /** Put a gated job back at the front (Step 05 pause gates:
     *  the item keeps its place, it is never failed by a gate). */
    public synchronized void addFirst(T item) {
        if (item == null) return;
        items.add(0, item);
        modCount++;
    }

    /** Stable copy for screens/notifications to render. */
    public synchronized List<T> snapshot() {
        return new ArrayList<>(items);
    }

    @Override public synchronized T get(int index) {
        return items.get(index);
    }

    @Override public synchronized int size() {
        return items.size();
    }

    @Override public synchronized boolean add(T item) {
        return offer(item);
    }

    @Override public synchronized T remove(int index) {
        T item = items.remove(index);
        modCount++;
        return item;
    }

    @Override public synchronized boolean remove(Object item) {
        boolean removed = items.remove(item);
        if (removed) modCount++;
        return removed;
    }

    @Override public synchronized void clear() {
        items.clear();
        modCount++;
    }
}
