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

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

/**
 * Model a security key record associated with a registered service endpoint.
 *
 * <p>The optional {@code token} is the license token the remote service
 * presented when it opened the pairing session (for {@code tower} pairings this
 * is the SHA-256 checksum of the Enterprise license). It is captured so that a
 * request whose declared endpoint resolves to this record can be validated
 * against the license binding held by the license manager. It is {@code null}
 * for records created before this field existed, or when the remote service
 * paired without a token.
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public class PairingRecord {
    private String service;
    private String endpoint;
    private String pairingId;
    private byte[] privateKey;
    private byte[] publicKey;
    private Instant expiration;
    private String token;

    public PairingRecord() {
    }

    public PairingRecord(String service) {
        this.service = service;
    }

    public PairingRecord(String service, String endpoint) {
        this(service);
        this.endpoint = endpoint;
    }

    public PairingRecord(String service, String endpoint, String pairingId) {
        this(service, endpoint);
        this.pairingId = pairingId;
    }

    public PairingRecord(String service, String endpoint, String pairingId, byte... privateKey) {
        this(service, endpoint, pairingId);
        this.privateKey = privateKey;
    }

    public PairingRecord(String service, String endpoint, String pairingId, byte[] privateKey, byte... publicKey) {
        this(service, endpoint, pairingId, privateKey);
        this.publicKey = publicKey;
    }

    public PairingRecord(String service, String endpoint, String pairingId, byte[] privateKey, byte[] publicKey, Instant expiration) {
        this(service, endpoint, pairingId, privateKey, publicKey);
        this.expiration = expiration;
    }

    public PairingRecord(String service, String endpoint, String pairingId, byte[] privateKey, byte[] publicKey, Instant expiration, String token) {
        this(service, endpoint, pairingId, privateKey, publicKey, expiration);
        this.token = token;
    }

    public boolean isExpiredAt(Instant time) {
        return expiration == null || expiration.isBefore(time);
    }

    public boolean isExpired() {
        return isExpiredAt(Instant.now());
    }

    public String getService() {
        return service;
    }

    public void setService(String service) {
        this.service = service;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getPairingId() {
        return pairingId;
    }

    public void setPairingId(String pairingId) {
        this.pairingId = pairingId;
    }

    public byte[] getPrivateKey() {
        return privateKey;
    }

    public void setPrivateKey(byte... privateKey) {
        this.privateKey = privateKey;
    }

    public byte[] getPublicKey() {
        return publicKey;
    }

    public void setPublicKey(byte... publicKey) {
        this.publicKey = publicKey;
    }

    public Instant getExpiration() {
        return expiration;
    }

    public void setExpiration(Instant expiration) {
        this.expiration = expiration;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    /**
     * The private key and the license token are left out, so they never reach the logs. The trailing
     * {@code expired} flag matches the output of the Groovy {@code @ToString} this replaces.
     */
    @Override
    public String toString() {
        return "io.seqera.service.pairing.PairingRecord(" + service + ", " + endpoint + ", " + pairingId
                + ", " + Arrays.toString(publicKey) + ", " + expiration + ", " + isExpired() + ")";
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(service, endpoint, pairingId, expiration, token);
        result = 31 * result + Arrays.hashCode(privateKey);
        return 31 * result + Arrays.hashCode(publicKey);
    }

    public boolean canEqual(Object other) {
        return other instanceof PairingRecord;
    }

    @Override
    public boolean equals(Object obj) {
        if( this == obj )
            return true;
        if( !(obj instanceof PairingRecord that) || !that.canEqual(this) )
            return false;
        return Objects.equals(service, that.service)
                && Objects.equals(endpoint, that.endpoint)
                && Objects.equals(pairingId, that.pairingId)
                && Arrays.equals(privateKey, that.privateKey)
                && Arrays.equals(publicKey, that.publicKey)
                && Objects.equals(expiration, that.expiration)
                && Objects.equals(token, that.token);
    }
}
