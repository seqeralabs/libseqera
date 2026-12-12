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

package io.seqera.service.pairing.socket;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.micronaut.context.annotation.Value;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.scheduling.annotation.Scheduled;
import io.micronaut.websocket.CloseReason;
import io.micronaut.websocket.WebSocketSession;
import io.micronaut.websocket.annotation.OnClose;
import io.micronaut.websocket.annotation.OnMessage;
import io.micronaut.websocket.annotation.OnOpen;
import io.micronaut.websocket.annotation.ServerWebSocket;
import io.seqera.service.pairing.LicenseValidator;
import io.seqera.service.pairing.PairingConfig;
import io.seqera.service.pairing.PairingEndpoint;
import io.seqera.service.pairing.PairingService;
import io.seqera.service.pairing.socket.msg.PairingHeartbeat;
import io.seqera.service.pairing.socket.msg.PairingMessage;
import io.seqera.service.pairing.socket.msg.PairingResponse;
import io.seqera.util.string.StringUtils;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static io.seqera.random.LongRndKey.rndHex;

/**
 * Implements Wave pairing websocket server
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
@Singleton
@ExecuteOn(TaskExecutors.BLOCKING)
@ServerWebSocket("/pairing/{service}/token/{token}{?endpoint}")
public class PairingWebSocket {

    private static final Logger log = LoggerFactory.getLogger(PairingWebSocket.class);

    /**
     * Max size (in bytes) of a message received from the remote service, e.g. a {@code ProxyHttpResponse}
     * wrapping the full body of a Platform API response.
     *
     * Micronaut (core >= 4.10.27) enforces {@code @OnMessage(maxPayloadLength)} on the aggregated and
     * decompressed (permessage-deflate) message, defaulting to 64 KiB. Before that release only the
     * compressed size of each frame was bounded, so larger responses went through. Keep this explicit
     * and bounded to avoid closing the session with 1009 (message too big) on large responses.
     *
     * The old 64 KiB compressed-frame limit let through messages up to {@code 64 KiB x R} decompressed,
     * where {@code R} is the compression ratio: about 4-5x for config/error-report text, and up to about
     * 20x for repetitive params such as samplesheets (largest describe-workflow response observed in
     * prod: ~1.06 MiB). 4 MiB (= 64 KiB x 64) keeps about 3x headroom over that while bounding the
     * memory a single message can take.
     */
    public static final int MAX_PAYLOAD_LENGTH = 4 * 1024 * 1024;

    @Inject
    private PairingChannel channel;

    @Inject
    private PairingService pairingService;

    @Inject
    private PairingConfig config;

    @Inject
    @Nullable
    private LicenseValidator licenseValidator;

    /**
     * Max time a session that sends heartbeats may stay silent before it is unregistered and
     * closed. Clients send a heartbeat every 50 seconds. Zero or negative disables the check.
     */
    @Value("${wave.pairing.heartbeat-timeout:120s}")
    private Duration heartbeatTimeout;

    /**
     * The last heartbeat received by each session, keyed by session id. A session is tracked
     * from its first heartbeat, so clients that never send heartbeats are not affected.
     */
    private final Map<String,Heartbeat> heartbeats = new ConcurrentHashMap<>();

    /**
     * A heartbeat entry. It is compared by identity on purpose: a newer heartbeat of the same
     * session must never equal the one it replaces. Package-private so the intercepted subclass
     * Micronaut generates for {@code @ExecuteOn} can see it in the signature of the protected methods.
     */
    static final class Heartbeat {
        final String service;
        final String endpoint;
        final WebSocketSession session;
        final Instant time;

        Heartbeat(String service, String endpoint, WebSocketSession session, Instant time) {
            this.service = service;
            this.endpoint = endpoint;
            this.session = session;
            this.time = time;
        }

        String getService() {
            return service;
        }

        String getEndpoint() {
            return endpoint;
        }

        WebSocketSession getSession() {
            return session;
        }

        Instant getTime() {
            return time;
        }
    }

    @OnOpen
    public void onOpen(String service, String token, String endpoint, WebSocketSession session) {
        log.debug("Opening pairing session - endpoint: {} [sessionId: {}]", endpoint, session.getId());

        if( isDenyHost(endpoint) ) {
            log.warn("Pairing not allowed for endpoint: {}", endpoint);
            session.close(CloseReason.POLICY_VIOLATION);
            return;
        }

        // check for a valid connection token
        if( licenseValidator != null && !isLicenseTokenValid(token, endpoint) && config.getCloseSessionOnInvalidLicenseToken() ) {
            session.close(CloseReason.POLICY_VIOLATION);
            return;
        }

        // Register the client and the sender callback that it's needed to deliver
        // the message to the remote client
        channel.registerClient(service, endpoint, session.getId(), msg -> sendMessage(session, endpoint, msg));

        // acquire a pairing key and send it to the remote client, recording the
        // license token the remote service presented so requests declaring this
        // endpoint can later be validated against the license binding
        final io.seqera.service.pairing.exchange.PairingResponse resp = this.pairingService.acquirePairingKey(service, endpoint, token);
        final PairingResponse msg = new PairingResponse();
        msg.setMsgId(rndHex());
        msg.setPairingId(resp.getPairingId());
        msg.setPublicKey(resp.getPublicKey());
        sendAsync(session, endpoint, msg);
    }

    @OnMessage(maxPayloadLength = MAX_PAYLOAD_LENGTH)
    public void onMessage(String service, String token, String endpoint, PairingMessage message, WebSocketSession session) {
        if( !(message instanceof PairingHeartbeat) ) {
            // Collect a reply from the client and takes care to dispatch it
            // to the source instance.
            log.trace("Receiving message={} - endpoint: {} [sessionId: {}]", message, endpoint, session.getId());
            channel.receiveResponse(message);
            return;
        }
        log.trace("Receiving heartbeat - endpoint: {} [sessionId: {}]", endpoint, session.getId());
        // verify the pairing record is still available in the store
        // and close the session to force a reconnect if missing (e.g. after a Redis outage)
        if( pairingService.getPairingRecord(service, endpoint) == null ) {
            log.warn("Pairing record missing for endpoint: {} - closing session to force reconnect [sessionId: {}]", endpoint, session.getId());
            session.close(CloseReason.GOING_AWAY);
            return;
        }
        heartbeats.put(session.getId(), new Heartbeat(service, endpoint, session, Instant.now()));
        // send pong message
        final PairingHeartbeat pong = new PairingHeartbeat();
        pong.setMsgId(rndHex());
        sendAsync(session, endpoint, pong);
    }

    @OnClose
    public void onClose(String service, String token, String endpoint, WebSocketSession session) {
        log.debug("Closing pairing session - endpoint: {} [sessionId: {}]", endpoint, session.getId());
        heartbeats.remove(session.getId());
        channel.unregisterClient(service, endpoint, session.getId());
    }

    @Scheduled(initialDelay = "10s", fixedDelay = "10s")
    public void closeSilentSessions() {
        closeSilentSessions(Instant.now());
    }

    /**
     * Close the sessions with no heartbeat within the heartbeat timeout. When the connection drops
     * without a close frame, writes to the half-open socket still succeed, so the session keeps
     * taking messages from the outbound queue and they are lost until TCP gives up, which can take
     * minutes. The session is unregistered first so it stops taking messages right away, since
     * closing a half-open socket may not fire {@code @OnClose} promptly.
     */
    protected void closeSilentSessions(Instant now) {
        final Duration timeout = heartbeatTimeout;
        if( timeout == null || timeout.isNegative() || timeout.isZero() )
            return;
        final Instant deadline = now.minus(timeout);
        final List<Heartbeat> silent = heartbeats.values()
                .stream()
                .filter(it -> it.time.isBefore(deadline))
                .toList();
        silent.forEach(this::closeSilent);
    }

    protected void closeSilent(Heartbeat beat) {
        // skip when a newer heartbeat replaced this entry in the meantime
        if( !heartbeats.remove(beat.session.getId(), beat) )
            return;
        log.info("Closing silent pairing session - no heartbeat since {} - endpoint: {} [sessionId: {}]", beat.time, beat.endpoint, beat.session.getId());
        channel.unregisterClient(beat.service, beat.endpoint, beat.session.getId());
        try {
            beat.session.close(CloseReason.GOING_AWAY);
        }
        catch( Throwable e ) {
            log.debug("Unable to close silent pairing session {} - cause: {}", beat.session.getId(), e.getMessage());
        }
    }

    private void sendMessage(WebSocketSession session, String endpoint, PairingMessage msg) {
        log.trace("Sending message={} - endpoint: {} [sessionId: {}]", msg, endpoint, session.getId());
        sendAsync(session, endpoint, msg);
    }

    private void sendAsync(WebSocketSession session, String endpoint, PairingMessage msg) {
        session
            .sendAsync(msg)
            .exceptionally(ex -> logSendFailure(msg, endpoint, session));
    }

    private PairingMessage logSendFailure(PairingMessage msg, String endpoint, WebSocketSession session) {
        log.error("Failed to send message={} - endpoint: {} [sessionId: {}]", msg, endpoint, session.getId());
        return null;
    }

    protected boolean isLicenseTokenValid(String token, String endpoint) {
        // redact once, so no log statement in this method can reach for the raw token
        final String masked = StringUtils.redact(token);
        try {
            final LicenseValidator.LicenseCheckResult resp = licenseValidator.checkToken(token, "tower-enterprise");
            if( resp == null ) {
                log.warn("Failed license token validation for endpoint: {}; token: {}", endpoint, masked);
                return false;
            }

            if( resp.getExpiration().isBefore(Instant.now()) ) {
                // just warn about the license expiration - due not return return false
                // to prevent the interruption of the service
                log.warn("Expired license for customer with endpoint: {}; token: {}", endpoint, masked);
            }
            else {
                log.info("Validated license for customer with endpoint: {}; token: {}", endpoint, masked);
            }
            return true;
        }
        catch( HttpClientResponseException e ) {
            log.error("Failed license token validation - Unexpected response for endpoint: {}; token: {}; status: {}; message: {}", endpoint, masked, e.getStatus().getCode(), e.getMessage());
        }
        catch( Throwable e ) {
            log.error("Failed license token validation - Unexpected exception for endpoint: {}; token: {} - cause: {}", endpoint, masked, e.getMessage(), e);
        }
        // return 'true' when it's not possible to verify the license due to expected errors
        // to prevent a valid license is rejected due to transitory failures
        return true;
    }

    protected boolean isDenyHost(String endpoint) {
        // match the canonical form, so a change of case can't slip past the list
        final String target = PairingEndpoint.normalise(endpoint);
        final List<String> denyHosts = config.getDenyHosts();
        if( denyHosts == null )
            return false;
        for( String it : denyHosts ) {
            // lowercase the entry too, or a mis-cased entry would never match the canonical form
            if( it != null && !it.isEmpty() && target != null && target.contains(it.toLowerCase(Locale.ROOT)) )
                return true;
        }
        return false;
    }
}
