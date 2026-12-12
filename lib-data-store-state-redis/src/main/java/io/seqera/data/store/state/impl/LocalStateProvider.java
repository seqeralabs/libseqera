/*
 * Copyright 2026, Seqera Labs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package io.seqera.data.store.state.impl;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.micronaut.context.annotation.Requires;
import io.seqera.data.store.state.CountParams;
import io.seqera.data.store.state.CountResult;
import jakarta.inject.Singleton;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.jse.JsePlatform;

/**
 * Simple cache store implementation for development purpose
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
@Requires(missingProperty = "redis.uri")
@Singleton
public class LocalStateProvider implements StateProvider<String,String>, VersionProvider<String,String> {

    private static class Entry<V> {
        final V value;
        final Duration ttl;
        final Instant ts;

        Entry(V value) {
            this(value, null);
        }

        Entry(V value, Duration ttl) {
            this.value = value;
            this.ttl = ttl;
            this.ts = Instant.now();
        }

        boolean isExpired() {
            return ttl != null && !ts.plus(ttl).isAfter(Instant.now());
        }
    }

    private final Map<String,Entry<String>> store = new ConcurrentHashMap<>();

    private final Map<String,AtomicInteger> counters = new ConcurrentHashMap<>();

    @Override
    public String get(String key) {
        final Entry<String> entry = store.get(key);
        if( entry == null ) {
            return null;
        }
        if( entry.isExpired() ) {
            store.remove(key);
            return null;
        }
        return entry.value;
    }

    @Override
    public void put(String key, String value) {
        store.put(key, new Entry<>(value, null));
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        store.put(key, new Entry<>(value, ttl));
    }

    @Override
    public boolean putIfAbsent(String key, String value) {
        return putIfAbsent0(key, value, null) == null;
    }

    @Override
    public boolean putIfAbsent(String key, String value, Duration ttl) {
        return putIfAbsent0(key, value, ttl) == null;
    }

    @Override
    public synchronized CountResult<String> putJsonIfAbsentAndIncreaseCount(String key, String json, Duration ttl, CountParams counterKey, String luaScript) {
        final String counter = counterKey.getKey() + '/' + counterKey.getField();
        final boolean done = putIfAbsent0(key, json, ttl) == null;
        final AtomicInteger addr = counters.computeIfAbsent(counter, k -> new AtomicInteger());
        if( !done )
            return new CountResult<String>(false, get(key), addr.get());
        final int count = addr.incrementAndGet();
        // apply the conversion
        final Globals globals = JsePlatform.standardGlobals();
        globals.set("value", LuaValue.valueOf(json));
        globals.set("counter_value", LuaValue.valueOf(count));
        final LuaValue chunk = globals.load("return " + luaScript + ";");
        final LuaValue result = chunk.call();
        // store the result
        put(key, result.toString(), ttl);
        return new CountResult<String>(true, result.toString(), count);
    }

    private String putIfAbsent0(String key, String value, Duration ttl) {
        final Entry<String> entry = store.get(key);
        if( entry != null && entry.isExpired() )
            store.remove(key);
        final Entry<String> previous = store.putIfAbsent(key, new Entry<>(value, ttl));
        return previous != null ? previous.value : null;
    }

    private static final Pattern VERSION_HEAD = Pattern.compile("^\\{\"@v\":(\\d+)[,}]");

    private static final Pattern FRAME_LOOKALIKE = Pattern.compile("^\\{\"@v\":\\d");

    /*
     * Mirror of the Lua script in RedisStateProvider: only the head of the stored form
     * is inspected, and the captured digits are compared literally against the canonical
     * decimal rendering of the expected version - no parsing; an unframed value counts
     * as version '0', while a head that resembles a frame but has no terminator in the
     * window (impossible for a store-written frame) never matches any witness - null.
     */
    private static String versionOf(String value) {
        final String head = value.length() <= 28 ? value : value.substring(0, 28);
        final Matcher matcher = VERSION_HEAD.matcher(head);
        if( matcher.find() )
            return matcher.group(1);
        return FRAME_LOOKALIKE.matcher(head).find() ? null : "0";
    }

    @Override
    public boolean replaceIf(String key, long expected, String value, Duration ttl) {
        final Entry<String> entry = validEntry(key);
        // a null or empty stored value never matches, like the empty head of a
        // missing key in the Lua script this mirrors
        if( entry == null || entry.value == null || entry.value.isEmpty() )
            return false;
        if( !String.valueOf(expected).equals(versionOf(entry.value)) )
            return false;
        // compare-and-swap on the entry instance itself, so a concurrent write
        // landing in between makes this replace fail instead of overwriting it
        return store.replace(key, entry, new Entry<>(value, ttl));
    }

    private Entry<String> validEntry(String key) {
        final Entry<String> entry = store.get(key);
        if( entry != null && entry.isExpired() ) {
            store.remove(key);
            return null;
        }
        return entry;
    }

    @Override
    public void remove(String key) {
        store.remove(key);
    }

    @Override
    public void clear() {
        store.clear();
    }

}
