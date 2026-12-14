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
package io.seqera.data.command;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import io.micronaut.core.annotation.Nullable;
import io.seqera.data.store.state.VersionAware;

/**
 * Persistent state of a command, stored as JSON in the database.
 * Uses @JsonTypeInfo to preserve type information for params and result
 * during serialization, enabling proper deserialization without explicit type knowledge.
 *
 * <p>{@code errorsCount} counts processing errors that did <em>not</em> terminally fail the
 * command — a handler that threw is retried (see {@code CommandServiceImpl}), so this records how
 * many consecutive times it has thrown, for observability of a retry storm on an otherwise
 * non-terminal command. {@code error} holds the message of the most recent error, transient or
 * terminal — check {@code status == FAILED} to tell a terminal failure from a transient one, not
 * {@code error != null}. {@code modifiedAt} is refreshed on every state write, giving a
 * last-touched timestamp.
 *
 * <p>{@code version} is the optimistic-concurrency write witness (see {@link VersionAware}):
 * stamped by the state store on every write, injected on read, and carried unchanged through
 * every transition so a compare-and-swap lands only when the entry was not written since the
 * read the transition derives from. It is {@code @JsonIgnore}d — the store persists it in a
 * frame outside the payload, which is the single source of truth — and never assigned by
 * callers.
 *
 * @param id command id
 * @param type command type discriminator
 * @param status current lifecycle status
 * @param params command parameters (polymorphic, type preserved via {@code @JsonTypeInfo});
 *        {@code null} once the command is terminal: only a live command is dispatched to its
 *        handler, and dropping them keeps a finished state small while it awaits expiry
 * @param result terminal result payload, if any (polymorphic)
 * @param error message of the most recent error, transient or terminal (nullable); terminal only
 *        when {@code status == FAILED}
 * @param errorsCount number of consecutive processing errors since the last successful
 *        processing; reset to 0 on any successful transition or recovery
 * @param createdAt when the command was first submitted
 * @param startedAt when the command first transitioned to PROCESSING (nullable)
 * @param modifiedAt when the command state was last written (nullable for pre-existing records)
 * @param completedAt when the command reached a terminal state (nullable)
 * @param version optimistic-concurrency version of the read this state derives from; 0 for a
 *        state never written through the store
 */
public record CommandState(
        String id,
        String type,
        CommandStatus status,
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
        @Nullable Object params,
        @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
        @Nullable Object result,
        @Nullable String error,
        int errorsCount,
        Instant createdAt,
        @Nullable Instant startedAt,
        @Nullable Instant modifiedAt,
        @Nullable Instant completedAt,
        @JsonIgnore long version
) implements VersionAware<CommandState> {

    /**
     * Create a new command state, pending its first processing.
     */
    public static CommandState create(String id, String type, Object params) {
        final Instant now = Instant.now();
        return new CommandState(
                id, type, CommandStatus.PENDING, params,
                null, null, 0, now, null, now, null, 0
        );
    }

    /**
     * Transition to PROCESSING status. A successful (non-throwing) transition, so the
     * consecutive-error streak is reset.
     */
    public CommandState toProcessing() {
        final Instant now = Instant.now();
        return new CommandState(
                id, type, CommandStatus.PROCESSING, params,
                result, error, 0, createdAt, now, now, completedAt, version
        );
    }

    /**
     * Transition to SUCCEEDED status with result, dropping the params.
     */
    public CommandState completed(Object result) {
        final Instant now = Instant.now();
        return new CommandState(
                id, type, CommandStatus.SUCCEEDED, null,
                result, null, 0, createdAt, startedAt, now, now, version
        );
    }

    /**
     * Transition to FAILED status with error, dropping the params.
     */
    public CommandState failed(String error) {
        final Instant now = Instant.now();
        return new CommandState(
                id, type, CommandStatus.FAILED, null,
                null, error, errorsCount, createdAt, startedAt, now, now, version
        );
    }

    /**
     * Transition to CANCELLED status, dropping the params.
     */
    public CommandState cancelled() {
        final Instant now = Instant.now();
        return new CommandState(
                id, type, CommandStatus.CANCELLED, null,
                null, null, 0, createdAt, startedAt, now, now, version
        );
    }

    /**
     * Record a non-terminal processing error: keep the current status (the command stays retryable),
     * increment the consecutive-error count, capture the message, and refresh {@code modifiedAt}.
     * Called when a handler throws and the command is kept in the queue for retry.
     */
    public CommandState withError(String message) {
        return new CommandState(
                id, type, status, params,
                result, message, errorsCount + 1, createdAt, startedAt, Instant.now(), completedAt, version
        );
    }

    /**
     * Clear the consecutive-error streak after a recovery, without changing status. Refreshes
     * {@code modifiedAt}. {@code error} is retained as a historical marker of the last error seen.
     */
    public CommandState clearErrors() {
        return new CommandState(
                id, type, status, params,
                result, error, 0, createdAt, startedAt, Instant.now(), completedAt, version
        );
    }

    /**
     * Create a copy of this state carrying the specified optimistic-concurrency version.
     * Called by the state store, which injects on read the version of the stored entry —
     * never by application code.
     */
    @Override
    public CommandState withVersion(long version) {
        return new CommandState(
                id, type, status, params,
                result, error, errorsCount, createdAt, startedAt, modifiedAt, completedAt, version
        );
    }

    /**
     * Apply a command result to transition to the appropriate terminal state.
     *
     * @param result The command result
     * @return The new state with the result applied
     */
    public CommandState applyResult(CommandResult<?> result) {
        return switch (result.status()) {
            case SUCCEEDED -> completed(result.result());
            case FAILED -> failed(result.error());
            case CANCELLED -> cancelled();
            default -> failed("Unexpected result status: " + result.status());
        };
    }
}
