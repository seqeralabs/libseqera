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

package io.seqera.service.pairing;

import java.security.KeyPair;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import io.seqera.random.LongRndKey;
import io.seqera.service.pairing.exchange.PairingResponse;
import io.seqera.tower.crypto.AsymmetricCipher;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Implements the pairing service for Tower and Wave credentials federation
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
@Singleton
public class PairingServiceImpl implements PairingService {

    private static final Logger log = LoggerFactory.getLogger(PairingServiceImpl.class);

    @Inject
    private PairingStore store;

    @Inject
    private PairingConfig config;

    @Override
    public PairingResponse acquirePairingKey(String service, String endpoint) {
        return acquirePairingKey(service, endpoint, null);
    }

    @Override
    public PairingResponse acquirePairingKey(String service, String endpoint, String token) {
        final String key = makeKey(service, endpoint);

        PairingRecord entry = store.get(key);
        if( entry == null || entry.isExpired() ) {
            entry = createRecord(key, service, endpoint, token);
        }
        else {
            log.trace("Paired already with service '{}' at address {} - pairing id: {} (key: {})", service, endpoint, entry.getPairingId(), key);
            refreshToken(key, entry, token);
        }

        final PairingResponse response = new PairingResponse();
        response.setPairingId(entry.getPairingId());
        response.setPublicKey(Base64.getEncoder().encodeToString(entry.getPublicKey()));
        return response;
    }

    private PairingRecord createRecord(String key, String service, String endpoint, String token) {
        final String pairingId = LongRndKey.rndLong().toString();
        log.debug("Pairing with service '{}' at address {} - pairing id: {} (key: {})", service, endpoint, pairingId, key);
        final KeyPair keyPair = generate();
        final Instant expiration = Instant.now().plus(config.getKeyLease());
        final PairingRecord record = new PairingRecord(service, endpoint, pairingId,
                keyPair.getPrivate().getEncoded(), keyPair.getPublic().getEncoded(), expiration, token);
        store.put(key, record);
        return record;
    }

    /**
     * Refresh the license token on the existing record so a token rotation
     * is reflected without waiting for the record to expire
     */
    private void refreshToken(String key, PairingRecord entry, String token) {
        if( token == null || token.equals(entry.getToken()) )
            return;
        entry.setToken(token);
        store.put(key, entry);
    }

    @Override
    public PairingRecord getPairingRecord(String service, String endpoint) {
        final String uid = makeKey(service, endpoint);
        return store.get(uid);
    }

    protected static String makeKey(String service, String towerEndpoint) {
        // one key for every spelling of the same address, see PairingEndpoint
        final Map<String,Object> attrs = new LinkedHashMap<>();
        attrs.put("service", service);
        attrs.put("towerEndpoint", PairingEndpoint.normalise(towerEndpoint));
        try {
            return CacheKey.md5(attrs);
        }
        catch( NoSuchAlgorithmException e ) {
            throw new IllegalStateException("Unable to compute the pairing key", e);
        }
    }

    protected static KeyPair generate() {
        final AsymmetricCipher cipher = AsymmetricCipher.getInstance();
        return cipher.generateKeyPair();
    }
}
