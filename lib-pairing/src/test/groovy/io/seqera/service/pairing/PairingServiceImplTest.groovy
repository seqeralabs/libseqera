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

import java.time.Duration
import java.time.Instant

import spock.lang.Specification

/**
 * Tests for {@link PairingServiceImpl}
 */
class PairingServiceImplTest extends Specification {

    private PairingServiceImpl service(PairingStore store) {
        def result = new PairingServiceImpl()
        result.@store = store
        result.@config = Mock(PairingConfig) { getKeyLease() >> Duration.ofDays(1) }
        return result
    }

    def 'should keep the pairing key of the 2.0.0 release'() {
        expect: 'the store key must not change, or paired services would lose their records on upgrade'
        PairingServiceImpl.makeKey('tower', 'https://tower.example.com') == '2d920a4f764a7f9116e14eb3b0b4cd8f'
        PairingServiceImpl.makeKey('tower', 'HTTPS://Tower.Example.com:443/') == '2d920a4f764a7f9116e14eb3b0b4cd8f'
        PairingServiceImpl.makeKey('tower', null) == '59e8c6ec0c54d22ac15c80e10381fcae'
        and:
        PairingServiceImpl.makeKey('wave', 'https://tower.example.com') != PairingServiceImpl.makeKey('tower', 'https://tower.example.com')
    }

    def 'should refresh the token of a valid record only when it changes'() {
        given:
        def store = Mock(PairingStore)
        def service = service(store)
        def key = PairingServiceImpl.makeKey('tower', 'https://tower.example.com')
        def record = new PairingRecord('tower', 'https://tower.example.com', 'id-1', 'priv'.bytes, 'pub'.bytes, Instant.now().plusSeconds(3600), 'tk-1')

        when: 'the same token is presented'
        def resp = service.acquirePairingKey('tower', 'https://tower.example.com', 'tk-1')
        then:
        1 * store.get(key) >> record
        0 * store.put(_, _)
        and:
        resp.pairingId == 'id-1'
        resp.publicKey == 'pub'.bytes.encodeBase64().toString()

        when: 'no token is presented'
        service.acquirePairingKey('tower', 'https://tower.example.com')
        then: 'the stored token is kept'
        1 * store.get(key) >> record
        0 * store.put(_, _)
        record.token == 'tk-1'

        when: 'a rotated token is presented'
        resp = service.acquirePairingKey('tower', 'https://tower.example.com', 'tk-2')
        then: 'the record is updated in place, keeping its keys and pairing id'
        1 * store.get(key) >> record
        1 * store.put(key, { PairingRecord it -> it.is(record) && it.token == 'tk-2' && it.pairingId == 'id-1' })
        and:
        resp.pairingId == 'id-1'
    }
}
