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
}
