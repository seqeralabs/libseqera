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

/**
 * Hold Redis/Jedis lock acquired with {@link JedisLockManager}
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public class JedisLock implements AutoCloseable {

    private final JedisLockManager manager;

    private final String lockKey;

    private final String instanceId;

    JedisLock(JedisLockManager manager, String lockKey, String instanceId) {
        this.manager = manager;
        this.lockKey = lockKey;
        this.instanceId = instanceId;
    }

    public String getInstanceId() {
        return instanceId;
    }

    /**
     * Release the lock instance.
     *
     * See also {@link JedisLockManager#acquire(String, Duration)}
     *
     * @return
     *      {@code true} if the lock has been released correctly, or {@code false} if the lock cannot be released
     *      because is hold by another instance
     */
    public boolean release() {
        return manager.release(lockKey, instanceId);
    }

    /**
     * Close the lock by invoking #release method
     */
    @Override
    public void close() throws Exception {
        release();
    }
}
