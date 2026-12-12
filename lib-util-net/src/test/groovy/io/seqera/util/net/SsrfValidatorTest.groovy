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

package io.seqera.util.net

import spock.lang.Specification
import spock.lang.Unroll

/**
 * Tests for SsrfValidator utility class
 *
 * @author Munish Chouhan <munish.chouhan@seqera.io>
 */
class SsrfValidatorTest extends Specification {

    @Unroll
    def 'should reject private IP addresses: #ip'() {
        when:
        SsrfValidator.validateHost(ip)

        then:
        def e = thrown(SsrfValidationException)
        e.message.contains('Invalid registry hostname') || e.message.contains('localhost')

        where:
        ip << [
            '10.0.0.1',
            '10.255.255.255',
            '172.16.0.1',
            '172.31.255.255',
            '192.168.1.1',
            '192.168.255.255',
            '127.0.0.1',
            '127.0.0.2',
            '169.254.169.254',  // AWS metadata service
        ]
    }

    @Unroll
    def 'should reject localhost variations: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        def e = thrown(SsrfValidationException)
        e.message.contains('localhost') || e.message.contains('Invalid registry hostname')

        where:
        host << [
            'localhost',
            'LOCALHOST',
            'localhost.localdomain'
        ]
    }

    @Unroll
    def 'should accept public hostnames: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        noExceptionThrown()

        where:
        host << [
            'docker.io',
            'registry-1.docker.io',
            'quay.io',
            'ghcr.io',
            'gcr.io',
            'public.ecr.aws',
            'example.com',
            'github.com'
        ]
    }

    @Unroll
    def 'should reject the wildcard address: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        def e = thrown(SsrfValidationException)
        e.message == 'Invalid registry hostname'

        where:
        host << [
            '0',
            '0.0',
            '0.0.0.0',
            '0:8080',
            '::',
            '[::]:5000',
        ]
    }

    @Unroll
    def 'should reject the "this network" range 0.0.0.0/8: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        def e = thrown(SsrfValidationException)
        e.message == 'Invalid registry hostname'

        where:
        host << [
            '0.0.0.1',
            '0.1.2.3',
            '0.255.255.255:5000',
        ]
    }

    @Unroll
    def 'should reject the shared address space 100.64.0.0/10: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        def e = thrown(SsrfValidationException)
        e.message == 'Invalid registry hostname'

        where:
        host << [
            '100.64.0.0',
            '100.64.0.1',
            '100.100.100.200',  // Alibaba Cloud metadata service
            '100.127.255.255',
            '::ffff:100.100.100.200',  // IPv4-mapped
            '[::ffff:100.64.0.1]:5000',
        ]
    }

    @Unroll
    def 'should accept the addresses next to the shared address space: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        noExceptionThrown()

        where:
        host << [
            '1.0.0.0',
            '100.63.255.255',
            '100.128.0.0',
        ]
    }

    @Unroll
    def 'should reject the other special-purpose IPv4 ranges: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        def e = thrown(SsrfValidationException)
        e.message == 'Invalid registry hostname'

        where:
        host << [
            '192.0.0.0',        // IETF protocol assignments 192.0.0.0/24
            '192.0.0.255',
            '192.0.2.1',        // documentation 192.0.2.0/24
            '192.88.99.1',      // 6to4 relay anycast 192.88.99.0/24
            '198.18.0.0',       // benchmarking 198.18.0.0/15
            '198.19.255.255',
            '198.19.0.1:5000',
            '198.51.100.1',     // documentation 198.51.100.0/24
            '203.0.113.1',      // documentation 203.0.113.0/24
            '240.0.0.0',        // reserved 240.0.0.0/4
            '255.255.255.255',
        ]
    }

    @Unroll
    def 'should accept the addresses next to the other special-purpose IPv4 ranges: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        noExceptionThrown()

        where:
        host << [
            '191.255.255.255',
            '192.0.1.0',
            '192.0.3.0',
            '192.88.98.255',
            '192.88.100.0',
            '198.17.255.255',
            '198.20.0.0',
            '198.51.99.255',
            '198.51.101.0',
            '203.0.112.255',
            '203.0.114.0',
            '223.255.255.255',
        ]
    }

    @Unroll
    def 'should reject IPv6 addresses embedding an internal IPv4 address: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        def e = thrown(SsrfValidationException)
        e.message == 'Invalid registry hostname'

        where:
        host << [
            '::10.0.0.1',               // IPv4-compatible
            '[::127.0.0.1]:5000',
            '::100.64.0.1',
            '::ffff:0:10.0.0.1',        // IPv4-translated
            '[::ffff:0:127.0.0.1]:5000',
            '::ffff:0:6464:64c8',       // IPv4-translated 100.100.100.200
            '64:ff9b::6464:64c8',       // NAT64 of 100.100.100.200
            '64:ff9b::a9fe:a9fe',       // NAT64 of 169.254.169.254
            '64:ff9b::7f00:1',          // NAT64 of 127.0.0.1
            '64:ff9b::c612:1',          // NAT64 of 198.18.0.1
            '2002:6464:64c8::1',        // 6to4 of 100.100.100.200
            '[2002:c0a8:101::1]:5000',  // 6to4 of 192.168.1.1
            '2002:0:1::1',              // 6to4 of 0.0.0.1
        ]
    }

    @Unroll
    def 'should accept IPv6 addresses embedding a public IPv4 address: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        noExceptionThrown()

        where:
        host << [
            '::8.8.8.8',
            '::ffff:0:8.8.8.8',
            '64:ff9b::808:808',
            '2002:808:808::1',
            '2001:4860:4860::8888',  // not an embedding prefix
        ]
    }

    def 'should reject null or empty inputs'() {
        when:
        SsrfValidator.validateHost(null)

        then:
        thrown(SsrfValidationException)

        when:
        SsrfValidator.validateHost('')

        then:
        thrown(SsrfValidationException)
    }

    def 'should reject cloud metadata service IPs'() {
        when:
        SsrfValidator.validateHost('169.254.169.254')

        then:
        def e = thrown(SsrfValidationException)
        e.message.contains('Invalid registry hostname')
    }

    @Unroll
    def 'should strip port and reject private host:port inputs: #hostPort'() {
        when:
        SsrfValidator.validateHost(hostPort)

        then:
        thrown(SsrfValidationException)

        where:
        hostPort << [
            '192.168.1.1:5000',
            '10.0.0.1:8080',
            '127.0.0.1:5000',
        ]
    }

    @Unroll
    def 'should reject IPv6 loopback and private addresses: #host'() {
        when:
        SsrfValidator.validateHost(host)

        then:
        thrown(SsrfValidationException)

        where:
        host << [
            '::1',
            '0000:0000:0000:0000:0000:0000:0000:0001',
            '[::1]:5000',
        ]
    }

    @Unroll
    def 'should extract hostname from URL and accept public registries: #url'() {
        when:
        SsrfValidator.validateHost(url)

        then:
        noExceptionThrown()

        where:
        url << [
            'https://registry-1.docker.io',
            'https://quay.io',
            'https://ghcr.io',
            'http://registry-1.docker.io',
            'https://gcr.io/some/path',
        ]
    }

    @Unroll
    def 'should extract hostname from URL and reject private hosts: #url'() {
        when:
        SsrfValidator.validateHost(url)

        then:
        thrown(SsrfValidationException)

        where:
        url << [
            'http://localhost:8080',
            'https://localhost/v2',
            'http://127.0.0.1:5000',
            'http://10.0.0.1:8080',
            'http://192.168.1.1:5000',
            'https://169.254.169.254/latest/meta-data',
        ]
    }
}
