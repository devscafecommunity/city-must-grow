package com.devscafe.citymustgrow.core.structure;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * What was last made of each of a bounded number of keys, for work that always gives the same
 * answer: the answer asked for longest ago is the one forgotten. Safe from any thread; two threads
 * asking for the same new key at once may both make it, and either answer is kept.
 */
final class Remembered<K, V> {

    private final int most;
    private final Map<K, V> known = new LinkedHashMap<>(16, 0.75f, true);

    Remembered(int most) {
        if (most <= 0) {
            throw new IllegalArgumentException("nothing to remember: " + most);
        }
        this.most = most;
    }

    V get(K key, Function<K, V> make) {
        synchronized (known) {
            var found = known.get(key);
            if (found != null) {
                return found;
            }
        }
        var made = make.apply(key);
        synchronized (known) {
            known.put(key, made);
            var oldest = known.keySet().iterator();
            while (known.size() > most && oldest.hasNext()) {
                oldest.next();
                oldest.remove();
            }
        }
        return made;
    }

    int size() {
        synchronized (known) {
            return known.size();
        }
    }
}
