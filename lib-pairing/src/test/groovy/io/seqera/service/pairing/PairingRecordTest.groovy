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

package io.seqera.service.pairing

import java.time.Instant

import spock.lang.Specification

/**
 * Tests for {@link PairingRecord} model methods
 */
class PairingRecordTest extends Specification {

    def 'should render toString without the private key and the token'() {
        given:
        def record = new PairingRecord('tower', 'http://x', 'id1', [1,2] as byte[], [3,4] as byte[], Instant.EPOCH, 'the-token')

        expect: 'the same output as the Groovy @ToString of the 2.0.0 release, expired flag included'
        record.toString() == 'io.seqera.service.pairing.PairingRecord(tower, http://x, id1, [3, 4], 1970-01-01T00:00:00Z, true)'
        and:
        new PairingRecord().toString() == 'io.seqera.service.pairing.PairingRecord(null, null, null, null, null, true)'
        new PairingRecord('tower', 'http://x', 'id1', null, null, Instant.now().plusSeconds(60)).toString().endsWith(', false)')
    }

    def 'should compare byte array fields by content'() {
        given:
        def exp = Instant.parse('2025-06-15T10:30:00Z')
        def a = new PairingRecord('tower', 'http://x', 'id1', 'priv'.bytes, 'pub'.bytes, exp, 'tk')
        def b = new PairingRecord('tower', 'http://x', 'id1', 'priv'.bytes, 'pub'.bytes, exp, 'tk')

        expect:
        a == b
        a.hashCode() == b.hashCode()
        and:
        a != new PairingRecord('tower', 'http://x', 'id1', 'other'.bytes, 'pub'.bytes, exp, 'tk')
        a != new PairingRecord('tower', 'http://x', 'id1', 'priv'.bytes, 'other'.bytes, exp, 'tk')
        a != new PairingRecord('tower', 'http://x', 'id1', 'priv'.bytes, 'pub'.bytes, exp, 'other')
        a != new PairingRecord('tower', 'http://x', 'id1', 'priv'.bytes, 'pub'.bytes, exp.plusSeconds(1), 'tk')
        a != null
        a != 'foo'
        and:
        new PairingRecord() == new PairingRecord()
    }

    def 'should create a record with each tuple constructor'() {
        expect:
        new PairingRecord('s').service == 's'
        new PairingRecord('s', 'e').endpoint == 'e'
        new PairingRecord('s', 'e', 'p').pairingId == 'p'
        new PairingRecord('s', 'e', 'p', [1] as byte[]).privateKey == [1] as byte[]
        new PairingRecord('s', 'e', 'p', [1] as byte[], [2] as byte[]).publicKey == [2] as byte[]
        new PairingRecord('s', 'e', 'p', [1] as byte[], [2] as byte[], Instant.EPOCH).expiration == Instant.EPOCH
        new PairingRecord('s', 'e', 'p', [1] as byte[], [2] as byte[], Instant.EPOCH, 't').token == 't'
        and: 'the omitted fields stay null'
        new PairingRecord('s', 'e').pairingId == null
        new PairingRecord('s', 'e', 'p', [1] as byte[], [2] as byte[], Instant.EPOCH).token == null
    }

    def 'should check expiration'() {
        given:
        def now = Instant.parse('2025-06-15T10:30:00Z')

        expect:
        new PairingRecord().isExpiredAt(now)
        new PairingRecord(expiration: now.minusSeconds(1)).isExpiredAt(now)
        !new PairingRecord(expiration: now).isExpiredAt(now)
        !new PairingRecord(expiration: now.plusSeconds(1)).isExpiredAt(now)
        and:
        new PairingRecord(expiration: Instant.now().minusSeconds(1)).isExpired()
        !new PairingRecord(expiration: Instant.now().plusSeconds(60)).isExpired()
    }
}
