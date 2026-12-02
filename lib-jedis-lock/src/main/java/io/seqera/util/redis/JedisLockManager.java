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

package io.seqera.util.redis;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeoutException;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.params.SetParams;

/**
 * Implement a Redis lock.
 *
 * NOTE:
 *  - This only works for single instance cluster.
 *
 *  - This implementation is a simplified version of the algorithm described
 *    at this page https://redis.io/docs/latest/develop/use/patterns/distributed-locks/
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public class JedisLockManager {

    private static final Duration DEFAULT_ACQUIRE_RETRY_INTERVAL = Duration.ofMillis(100);
    private static final Duration DEFAULT_LOCK_AUTO_EXPIRE_DURATION = Duration.ofMinutes(5);

    // deletes the key only while it still holds this instance id: the lock may have expired
    // and been taken by a different instance
    private static final String RELEASE_SCRIPT = """
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            else
                -- lock is held by another instance
                return 0
            end
            """;

    private final Jedis conn;
    private long lockAutoExpireDuration = DEFAULT_LOCK_AUTO_EXPIRE_DURATION.toMillis();
    private long acquireRetryInterval = DEFAULT_ACQUIRE_RETRY_INTERVAL.toMillis();

    /**
     * Creates a lock manager instance for the given {@link Jedis} connection object
     *
     * @param conn The {@link Jedis} object holding a the connection with Redis
     */
    public JedisLockManager(Jedis conn) {
        if (conn == null)
            throw new IllegalArgumentException("Jedis connection cannot be null");
        this.conn = conn;
    }

    public JedisLockManager withLockAutoExpireDuration(Duration lockAutoExpireDuration) {
        if (lockAutoExpireDuration == null || lockAutoExpireDuration.isZero())
            throw new IllegalArgumentException("Lock auto-expire duration cannot be null or zero");
        this.lockAutoExpireDuration = lockAutoExpireDuration.toMillis();
        return this;
    }

    public JedisLockManager withAcquireRetryInterval(Duration acquireRetryInterval) {
        if (acquireRetryInterval == null || acquireRetryInterval.isZero())
            throw new IllegalArgumentException("Acquire retry interval cannot be null or zero");
        this.acquireRetryInterval = acquireRetryInterval.toMillis();
        return this;
    }

    /**
     * Try to acquire a lock for the given key
     *
     * @param lockKey
     *      The key representing the lock to acquired
     * @return
     *      A {@link JedisLock} object if the lock has been acquired successfully or {@code null} otherwise
     */
    public JedisLock tryAcquire(String lockKey) {
        final String instanceId = UUID.randomUUID().toString();
        // the `NX` param set the key only if it does not exist and PX to protect from deadlocks
        final String ret = conn.set(lockKey, instanceId, new SetParams().nx().px(lockAutoExpireDuration));
        if (!"OK".equals(ret))
            return null;
        return new JedisLock(this, lockKey, instanceId);
    }

    /**
     * Acquire a Redis lock for the given key, awaiting until it is available or the timeout expires
     *
     * @param lockKey
     *      The key representing the lock to acquired
     * @param timeout
     *      How long it can block to acquire the lock. When {@code null} or zero await forever
     * @return
     *      The {@link JedisLock} for the given key
     * @throws TimeoutException
     *      Thrown when the lock cannot be acquired within the given timeout
     * @throws InterruptedException
     *      Thrown when the thread is interrupted while waiting to retry
     */
    public JedisLock acquire(String lockKey, Duration timeout) throws TimeoutException, InterruptedException {
        final long timeoutMs = timeout != null ? timeout.toMillis() : 0;
        final long start = System.currentTimeMillis();
        while (true) {
            final JedisLock lock = tryAcquire(lockKey);
            if (lock != null)
                return lock;
            final long delta = System.currentTimeMillis() - start;
            if (timeoutMs != 0 && delta > timeoutMs)
                throw new TimeoutException("Redis lock '" + lockKey + "' timed out after " + Duration.ofMillis(delta));
            Thread.sleep(acquireRetryInterval);
        }
    }

    /**
     * Release a given lock. This method is not meant to be invoked directly, but via {@link JedisLock}
     *
     * @param lockKey
     *      The lock key
     * @param instanceId
     *      Unique Id representing the invoking client
     * @return
     *      {@code true} if the lock has been released correctly, or {@code false} if the lock cannot be released
     *      because is hold by another instance
     */
    boolean release(String lockKey, String instanceId) {
        return Long.valueOf(1L).equals(conn.eval(RELEASE_SCRIPT, 1, lockKey, instanceId));
    }

}
