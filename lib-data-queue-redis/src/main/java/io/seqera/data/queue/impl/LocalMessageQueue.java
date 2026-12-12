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

package io.seqera.data.queue.impl;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import io.micronaut.context.annotation.Requires;
import io.seqera.activator.redis.RedisActivator;
import io.seqera.data.queue.MessageQueue;
import jakarta.inject.Singleton;

/**
 * Implement a message broker based on a simple blocking queue.
 * This is only meant for local/development purposes
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
@Requires(missingBeans = RedisActivator.class)
@Singleton
public class LocalMessageQueue implements MessageQueue<String> {

    private final ConcurrentHashMap<String, LinkedBlockingQueue<String>> store = new ConcurrentHashMap<>();

    private LinkedBlockingQueue<String> queue(String target) {
        return store.computeIfAbsent(target, it -> new LinkedBlockingQueue<>());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void offer(String target, String message) {
        queue(target).offer(message);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String poll(String target) {
        return queue(target).poll();
    }

    /**
     * {@inheritDoc}
     *
     * <p>A non-positive timeout waits indefinitely. If the calling thread is interrupted
     * while waiting, its interrupted status is restored and {@code null} is returned.</p>
     */
    @Override
    public String poll(String target, Duration timeout) {
        final LinkedBlockingQueue<String> q = queue(target);
        final long millis = timeout.toMillis();
        try {
            return millis > 0
                    ? q.poll(millis, TimeUnit.MILLISECONDS)
                    : q.take();
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int length(String target) {
        final LinkedBlockingQueue<String> q = store.get(target);
        return q != null ? q.size() : 0;
    }
}
