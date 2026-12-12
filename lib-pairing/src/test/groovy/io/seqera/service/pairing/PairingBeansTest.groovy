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

import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Requires
import io.seqera.data.store.state.impl.LocalStateProvider
import io.seqera.service.pairing.socket.PairingChannel
import io.seqera.service.pairing.socket.PairingInboundStore
import io.seqera.service.pairing.socket.PairingOutboundQueue
import io.seqera.service.pairing.socket.PairingWebSocket
import jakarta.inject.Singleton
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification
import spock.lang.Unroll

/**
 * Verify the library beans are generated and wired, as an application would load them.
 *
 * Micronaut's Java annotation processor skips classes assignable to {@code GroovyObject},
 * so a bean whose supertype is still Groovy builds and unit-tests fine but is missing at runtime.
 */
class PairingBeansTest extends Specification {

    @Requires(env = 'pairing-beans-test')
    @Singleton
    static class TestPairingConfig implements PairingConfig {
        Duration keyLease = Duration.ofDays(1)
        Duration keyDuration = Duration.ofDays(30)
        Duration channelTimeout = Duration.ofSeconds(5)
        Duration channelAwaitTimeout = Duration.ofMillis(100)
        boolean closeSessionOnInvalidLicenseToken = false
        List<String> denyHosts = []
    }

    @Shared
    @AutoCleanup
    ApplicationContext context = ApplicationContext.run('pairing-beans-test')

    @Unroll
    def 'should load the #TYPE.simpleName bean'() {
        expect:
        context.containsBean(TYPE)
        context.getBean(TYPE) != null

        where:
        TYPE << [
                PairingService,
                PairingServiceImpl,
                PairingStore,
                PairingChannel,
                PairingInboundStore,
                PairingOutboundQueue,
                PairingWebSocket ]
    }

    def 'should wire the pairing service to the local state store'() {
        given:
        def service = context.getBean(PairingService)

        when:
        def resp = service.acquirePairingKey('tower', 'https://tower.example.com', 'tk')
        then:
        resp.pairingId
        resp.publicKey
        and:
        service.getPairingRecord('tower', 'https://TOWER.example.com/').pairingId == resp.pairingId
        and:
        context.getBean(PairingStore).@config instanceof TestPairingConfig
        context.containsBean(LocalStateProvider)
    }
}
