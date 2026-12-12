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

package io.seqera.service.pairing.socket.msg

import io.seqera.service.pairing.socket.PairingMessageEncodeStrategy
import spock.lang.Specification

/**
 * Tests for the pairing message models: constructors, equality, log rendering and wire format
 */
class PairingMessageModelTest extends Specification {

    def 'should create a proxy request with each tuple constructor'() {
        given:
        def headers = ['Accept': ['application/json']]

        expect:
        new ProxyHttpRequest().msgId == null
        new ProxyHttpRequest('m').msgId == 'm'
        new ProxyHttpRequest('m', 'GET').method == 'GET'
        new ProxyHttpRequest('m', 'GET', '/x').uri == '/x'
        new ProxyHttpRequest('m', 'GET', '/x', 'a').auth == 'a'
        new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b').body == 'b'
        new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b', headers).headers == headers
        and:
        new ProxyHttpRequest('m', 'GET').uri == null
        new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b').headers == null
    }

    def 'should create a proxy response with each tuple constructor'() {
        given:
        def headers = ['Accept': ['application/json']]

        expect:
        new ProxyHttpResponse().msgId == null
        new ProxyHttpResponse('m').msgId == 'm'
        new ProxyHttpResponse('m', 200).status == 200
        new ProxyHttpResponse('m', 200, 'b').body == 'b'
        new ProxyHttpResponse('m', 200, 'b', headers).headers == headers
        and:
        new ProxyHttpResponse('m', 200).body == null
        new ProxyHttpResponse('m', 200, 'b').headers == null
    }

    def 'should compare proxy messages by value'() {
        expect:
        new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b', ['A': ['1']]) == new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b', ['A': ['1']])
        new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b', ['A': ['1']]).hashCode() == new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b', ['A': ['1']]).hashCode()
        new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b', ['A': ['1']]) != new ProxyHttpRequest('m', 'GET', '/x', 'a', 'b', ['A': ['2']])
        new ProxyHttpRequest('m', 'GET') != new ProxyHttpRequest('m', 'POST')
        new ProxyHttpRequest('m') != new ProxyHttpResponse('m')
        and:
        new ProxyHttpResponse('m', 200, 'b', ['A': ['1']]) == new ProxyHttpResponse('m', 200, 'b', ['A': ['1']])
        new ProxyHttpResponse('m', 200, 'b', ['A': ['1']]).hashCode() == new ProxyHttpResponse('m', 200, 'b', ['A': ['1']]).hashCode()
        new ProxyHttpResponse('m', 200) != new ProxyHttpResponse('m', 404)
        and:
        new PairingHeartbeat('h') == new PairingHeartbeat('h')
        new PairingHeartbeat('h').hashCode() == new PairingHeartbeat('h').hashCode()
        new PairingHeartbeat('h') != new PairingHeartbeat('k')
        new PairingHeartbeat() == new PairingHeartbeat()
    }

    def 'should render messages in the log format of the 2.0.0 release'() {
        given:
        def headers = new LinkedHashMap<String,List<String>>()
        headers.put('Authorization', ['Bearer the-access-token'])
        headers.put('Content-Type', ['application/json'])

        expect:
        new ProxyHttpRequest('m1', 'GET', '/x?t=secret', 'auth-secret', 'body', headers).toString()
                == 'ProxyHttpRequest(msgId:m1, method:GET, uri:/x?****, auth:aut****, body:****, headers:[Authorization:[Bea****], Content-Type:[application/json]])'
        new ProxyHttpResponse('r1', 200, 'body', [:]).toString()
                == 'ProxyHttpResponse(msgId:r1, status:200, body:****, headers:[:])'
        new ProxyHttpResponse('r1').toString()
                == 'ProxyHttpResponse(msgId:r1, status:null, body:(null), headers:null)'
        new ProxyHttpResponse('r1', 200, 'b', ['X': null, 'Cookie': ['a=1', null]]).toString()
                == 'ProxyHttpResponse(msgId:r1, status:200, body:****, headers:[X:null, Cookie:[****, (null)]])'
        and:
        new PairingHeartbeat('h1').toString() == 'PairingHeartbeat(msgId:h1)'
        new PairingResponse(msgId: 'p1', pairingId: '123', publicKey: 'KEY').toString() == 'PairingResponse(msgId:p1, pairingId:123, publicKey:KEY)'
    }

    def 'should encode messages in the wire format of the 2.0.0 release'() {
        given:
        def encoder = PairingMessageEncodeStrategy.create()
        def headers = ['Accept': ['application/json']]

        expect:
        encoder.encode(new ProxyHttpRequest('m1', 'GET', '/x', 'a', 'b', headers))
                == '{"@type":"ProxyHttpRequest","auth":"a","body":"b","headers":{"Accept":["application/json"]},"method":"GET","msgId":"m1","uri":"/x"}'
        encoder.encode(new ProxyHttpResponse('m2', 200, 'ok', headers))
                == '{"@type":"ProxyHttpResponse","body":"ok","headers":{"Accept":["application/json"]},"msgId":"m2","status":200}'
        encoder.encode(new PairingHeartbeat('h1'))
                == '{"@type":"PairingHeartbeat","msgId":"h1"}'
        encoder.encode(new PairingResponse(msgId: 'p1', pairingId: '123', publicKey: 'KEY'))
                == '{"@type":"PairingResponse","msgId":"p1","pairingId":"123","publicKey":"KEY"}'
    }
}
