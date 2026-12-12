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

package io.seqera.data.store.future;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeoutException;

import io.micronaut.scheduling.TaskExecutors;
import io.seqera.serde.encode.StringEncodingStrategy;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * Implements a {@link FutureStore} that allow handling {@link CompletableFuture} objects
 * in a distributed environment.
 *
 * The main idea of this data structure is to create a {@link CompletableFuture} object
 * with a unique id. The future id is used to collect the future value via a distributed
 * Redis hash.
 *
 * The {@link CompletableFuture} cannot be shared across the partitions, however it can be completed
 * by any party having the same {@link AbstractFutureStore#prefix()}.
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public abstract class AbstractFutureStore<V> implements FutureStore<String,V> {

    private StringEncodingStrategy<V> encodingStrategy;

    private FutureHash<String> store;

    @Inject
    @Named(TaskExecutors.BLOCKING)
    private ExecutorService executor;

    public AbstractFutureStore(FutureHash<String> store, StringEncodingStrategy<V> encodingStrategy) {
        this.store = store;
        this.encodingStrategy = encodingStrategy;
    }

    public abstract String prefix();

    public abstract Duration getTimeout();

    public abstract Duration getPollInterval();

    /**
     * Create a new {@link CompletableFuture} instance. The future can be "completed" by this or any other instance
     * having the same {@link #prefix()} value.
     *
     * @param key A key identifying this future in an univocal manner.
     * @return A {@link CompletableFuture} object.
     */
    @Override
    public CompletableFuture<V> create(String key) {
        final String target = prefix() + key;
        return CompletableFuture.supplyAsync(() -> poll(target), executor);
    }

    /**
     * Poll the store until a value for the given key is available or the timeout expires.
     *
     * @param target The fully qualified (prefixed) key
     * @return The decoded value
     * @throws CompletionException wrapping a {@link TimeoutException} when no value is available within the timeout,
     *         or the {@link InterruptedException} when the polling thread is interrupted
     */
    private V poll(String target) {
        final long start = System.currentTimeMillis();
        final long max = getTimeout().toMillis();
        while( true ) {
            // try to poll a value
            final String result = store.take(target);
            // if it's available decode it and return it
            if( result != null ) {
                return encodingStrategy.decode(result);
            }
            // check if still can wait or timeout
            if( System.currentTimeMillis()-start > max )
                throw new CompletionException(new TimeoutException("Unable to retrieve a value for key: " + target));
            // sleep for a while
            pause(getPollInterval().toMillis());
        }
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CompletionException(e);
        }
    }

    /**
     * Notify the completion of a {@link CompletableFuture}. This method can be invoked by any
     * of the parties sharing the same {@link #prefix()} name, irrespective where the future object
     * was created with the {@link #create(java.lang.String)}  method.
     *
     * @param key The {@link CompletableFuture} unique key.
     * @param value The value objected to be assigned to the {@link CompletableFuture} identified by the {@code key} parameter.
     */
    @Override
    public void complete(String key, V value) {
        final Duration expiration = Duration.ofMillis(getTimeout().toMillis() * 20);
        final String encoded = encodingStrategy.encode(value);
        final String target = prefix() + key;
        // add the received value to corresponding queue
        store.put(target, encoded, expiration);
    }

}
