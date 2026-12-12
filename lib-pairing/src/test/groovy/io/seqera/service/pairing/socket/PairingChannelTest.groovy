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

package io.seqera.service.pairing.socket

import java.util.concurrent.CompletableFuture

import io.seqera.data.queue.MessageSender
import io.seqera.service.pairing.socket.msg.PairingMessage
import io.seqera.service.pairing.socket.msg.ProxyHttpRequest
import io.seqera.service.pairing.socket.msg.ProxyHttpResponse
import spock.lang.Specification
import spock.lang.Unroll

/**
 * Tests for {@link PairingChannel} routing
 */
class PairingChannelTest extends Specification {

    @Unroll
    def 'should route endpoint #ENDPOINT to target #TARGET'() {
        given:
        def inbound = Mock(PairingInboundStore)
        def outbound = Mock(PairingOutboundQueue)
        def channel = new PairingChannel()
        channel.@inbound = inbound
        channel.@outbound = outbound
        def sender = Mock(MessageSender)

        when:
        channel.registerClient('tower', ENDPOINT, 'client-1', sender)
        then:
        1 * outbound.registerClient(TARGET, 'client-1', sender)

        when:
        channel.unregisterClient('tower', ENDPOINT, 'client-1')
        then:
        1 * outbound.unregisterClient(TARGET, 'client-1')

        where:
        ENDPOINT                        | TARGET
        'https://tower.example.com'     | 'tower:tower.example.com'
        'HTTPS://Tower.Example.com:443/'| 'tower:tower.example.com'
        'http://tower.example.com:8080' | 'tower:tower.example.com:8080'
        'https://tower.example.com/api' | 'tower:tower.example.com/api'
        null                            | 'tower:'
        ''                              | 'tower:'
    }

    def 'should send a request and complete it with the response'() {
        given:
        def inbound = Mock(PairingInboundStore)
        def outbound = Mock(PairingOutboundQueue)
        def channel = new PairingChannel()
        channel.@inbound = inbound
        channel.@outbound = outbound
        and:
        def request = new ProxyHttpRequest('msg-1', 'GET', '/x')
        def response = new ProxyHttpResponse('msg-1', 200)
        def future = new CompletableFuture<PairingMessage>()

        when:
        CompletableFuture<ProxyHttpResponse> result = channel.sendRequest('tower', 'https://Tower.Example.com/', request)
        then:
        1 * inbound.create('msg-1') >> future
        1 * outbound.offer('tower:tower.example.com', request)
        and:
        result.is(future)

        when:
        channel.receiveResponse(response)
        then:
        1 * inbound.complete('msg-1', response)
    }
}
