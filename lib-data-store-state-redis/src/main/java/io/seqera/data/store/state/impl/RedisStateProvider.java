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
import java.util.List;

import io.micronaut.context.annotation.Requires;
import io.seqera.activator.redis.RedisActivator;
import io.seqera.data.store.state.CountParams;
import io.seqera.data.store.state.CountResult;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.params.SetParams;

/**
 * Redis based implementation for a {@link StateProvider}
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
@Requires(bean = RedisActivator.class)
@Singleton
public class RedisStateProvider implements StateProvider<String,String>, VersionProvider<String,String> {

    @Inject
    private JedisPool pool;

    @Override
    public String get(String key) {
        try( Jedis conn = pool.getResource() ) {
            return conn.get(key);
        }
    }

    @Override
    public void put(String key, String value) {
        put(key, value, null);
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        try( Jedis conn = pool.getResource() ) {
            final SetParams params = new SetParams();
            if( ttl != null )
                params.px(ttl.toMillis());
            conn.set(key, value, params);
        }
    }

    @Override
    public boolean putIfAbsent(String key, String value) {
        return putIfAbsent(key, value, null);
    }

    @Override
    public boolean putIfAbsent(String key, String value, Duration ttl) {
        try( Jedis conn = pool.getResource() ) {
            final SetParams params = new SetParams().nx();
            if( ttl != null )
                params.px(ttl.toMillis());
            final String result = conn.set(key, value, params);
            return "OK".equals(result);
        }
    }

    /*
     * Versioned compare-and-swap: replace the value at KEYS[1] only if the version carried
     * by its leading {"@v":N frame equals ARGV[1], resetting the TTL to ARGV[3] millis.
     * An unframed value counts as version 0; a missing key never matches. Only the head
     * of the stored value is inspected (GETRANGE), so the cost is independent of the
     * payload size.
     *
     * The digits are compared literally against the canonical decimal form of the
     * expected version - the only form a store-written frame can carry - so foreign
     * data whose head merely resembles a frame never matches and is left untouched:
     * a digit run whose terminator falls outside the 28-byte peek (impossible for a
     * store-written frame, whose head is at most 26 bytes) is refused outright rather
     * than falling through to unframed. LocalStateProvider mirrors the same comparison.
     *
     * NOTE: the whitespace is part of the script text, kept byte-identical to the
     * original so the script digest is unchanged.
     */
    private static final String REPLACE_IF =
            "\n"
            + "        local head = redis.call('GETRANGE', KEYS[1], 0, 27)\n"
            + "        if head == '' then return 0 end\n"
            + "        local ver = string.match(head, '^{\"@v\":(%d+)[,}]')\n"
            + "        if not ver and string.match(head, '^{\"@v\":%d') then return 0 end\n"
            + "        if (ver or '0') ~= ARGV[1] then return 0 end\n"
            + "        redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])\n"
            + "        return 1\n"
            + "        ";

    @Override
    public boolean replaceIf(String key, long expected, String value, Duration ttl) {
        try( Jedis conn = pool.getResource() ) {
            final Object result = conn.eval(REPLACE_IF, 1, key, String.valueOf(expected), value, Long.toString(ttl.toMillis()));
            return isNumber(result, 1L);
        }
    }

    /*
     * Set a value only the specified key does not exists, if the value can be set
     * the counter identified by the key provided via 'KEYS[2]' is incremented by 1,
     *
     * If the key already exists return the current key value.
     */
    private static String putAndIncrement(String luaScript) {
        return "\n"
            + "        local value = ARGV[1]\n"
            + "        local ttl = ARGV[2]\n"
            + "        local pattern = ARGV[3]  \n"
            + "        if redis.call('EXISTS', KEYS[1]) == 0 then\n"
            + "            -- increment the counter \n"
            + "            local counter_value = redis.call('HINCRBY', KEYS[2], KEYS[3], 1)\n"
            + "            value = " + luaScript + "\n"
            + "            redis.call('SET', KEYS[1], value, 'PX', ttl)\n"
            + "            -- return the updated value\n"
            + "            return {1, value, counter_value} \n"
            + "        else\n"
            + "            return {0, redis.call('GET', KEYS[1]), redis.call('HGET', KEYS[2], KEYS[3])}\n"
            + "        end\n"
            + "        ";
    }

    public CountResult<String> putJsonIfAbsentAndIncreaseCount(String key, String json, Duration ttl, String counter, String luaScript) {
        return putJsonIfAbsentAndIncreaseCount(key, json, ttl, CountParams.of(counter), luaScript);
    }

    @Override
    public CountResult<String> putJsonIfAbsentAndIncreaseCount(String key, String json, Duration ttl, CountParams counter, String mapping) {
        try( Jedis jedis = pool.getResource() ) {
            final Object result = jedis.eval(putAndIncrement(mapping), 3, key, counter.getKey(), counter.getField(), json, Long.toString(ttl.toMillis()));
            final List<?> list = (List<?>) result;
            return new CountResult<>(
                    isNumber(list.get(0), 1L),
                    list.get(1) != null ? list.get(1).toString() : null,
                    toInteger(list.get(2)));
        }
    }

    private static boolean isNumber(Object value, long expected) {
        return value instanceof Number n && n.longValue() == expected;
    }

    private static Integer toInteger(Object value) {
        if( value == null )
            return null;
        if( value instanceof Number n )
            return n.intValue();
        return Integer.valueOf(value.toString());
    }

    @Override
    public void remove(String key) {
        try( Jedis conn = pool.getResource() ) {
            conn.del(key);
        }
    }

    @Override
    public void clear() {
        try( Jedis conn = pool.getResource() ) {
            conn.flushAll();
        }
    }

}
