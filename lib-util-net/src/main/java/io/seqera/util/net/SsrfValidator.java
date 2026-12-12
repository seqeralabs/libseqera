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

package io.seqera.util.net;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Utility class to prevent Server-Side Request Forgery (SSRF) attacks
 * by validating hostnames before making HTTP requests.
 *
 * @author Munish Chouhan <munish.chouhan@seqera.io>
 */
public final class SsrfValidator {

    private static final Logger log = LoggerFactory.getLogger(SsrfValidator.class);

    private SsrfValidator() {}

    // Cloud metadata service IPs
    private static final Set<String> METADATA_IPS = Set.of(
        "169.254.169.254",  // AWS metadata service- https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/instancedata-data-retrieval.html
        "169.254.170.2",    // AWS ECS metadata service - https://docs.aws.amazon.com/AmazonECS/latest/developerguide/task-iam-roles.html
        "fd00:ec2::254"     // AWS IMDSv2 IPv6 - https://aws.amazon.com/blogs/aws/amazon-ec2-instance-metadata-service-imdsv2-by-default/
    );

    // Special-purpose IPv4 ranges that the InetAddress checks (loopback, link-local, site-local) miss.
    // No public registry lives in them, but clouds let internal hosts use them: GCP accepts all but
    // 0.0.0.0/8 as VPC subnet ranges (https://docs.cloud.google.com/vpc/docs/subnets), and AWS accepts
    // 100.64.0.0/10 and 198.19.0.0/16 as VPC CIDRs
    private static final List<Ipv4Range> SPECIAL_PURPOSE_IPV4_RANGES = List.of(
        Ipv4Range.of("this network", "0.0.0.0/8"),                 // RFC 1122; some kernels route it to the local host
        Ipv4Range.of("shared address space", "100.64.0.0/10"),     // RFC 6598; carrier-grade NAT, pod networks, Alibaba Cloud metadata
        Ipv4Range.of("IETF protocol assignments", "192.0.0.0/24"), // RFC 6890
        Ipv4Range.of("documentation", "192.0.2.0/24"),             // RFC 5737
        Ipv4Range.of("6to4 relay anycast", "192.88.99.0/24"),      // RFC 7526, deprecated
        Ipv4Range.of("benchmarking", "198.18.0.0/15"),             // RFC 2544
        Ipv4Range.of("documentation", "198.51.100.0/24"),          // RFC 5737
        Ipv4Range.of("documentation", "203.0.113.0/24"),           // RFC 5737
        Ipv4Range.of("reserved", "240.0.0.0/4")                    // RFC 1112, includes the broadcast address
    );

    // IPv6 prefixes whose address embeds an IPv4 address. Java already turns IPv4-mapped
    // addresses (::ffff:a.b.c.d) into an Inet4Address, so they need no prefix here.
    private static final byte[] IPV4_COMPATIBLE_PREFIX = new byte[12];  // ::a.b.c.d (RFC 4291, deprecated)
    private static final byte[] IPV4_TRANSLATED_PREFIX = {0, 0, 0, 0, 0, 0, 0, 0, (byte) 0xff, (byte) 0xff, 0, 0};  // ::ffff:0:a.b.c.d (RFC 2765, SIIT)
    private static final byte[] NAT64_PREFIX = {0x00, 0x64, (byte) 0xff, (byte) 0x9b, 0, 0, 0, 0, 0, 0, 0, 0};  // 64:ff9b::/96 (RFC 6052)
    private static final byte[] SIX_TO_FOUR_PREFIX = {0x20, 0x02};  // 2002::/16 (RFC 3056)
    private static final int IPV4_LENGTH = 4;

    // Localhost variations that should be rejected before DNS resolution
    private static final Set<String> LOCALHOST_NAMES = Set.of(
        "localhost",
        "localhost.localdomain",
        "0000:0000:0000:0000:0000:0000:0000:0001",
        "::1" // https://datatracker.ietf.org/doc/html/rfc4291#section-2.5.3
    );

    /**
     * Validates a hostname to ensure it doesn't resolve to internal/private resources
     *
     * @param host The hostname to validate
     * @throws SsrfValidationException if the hostname is potentially malicious
     */
    public static void validateHost(String host) {
        if (host == null || host.isEmpty()) {
            throw new SsrfValidationException("Host cannot be null or empty");
        }

        // Normalize host (lowercase, trim)
        host = host.toLowerCase().trim();

        // Extract hostname from URL if scheme is present
        host = extractHostname(host);

        // A null host (e.g. an authority-less URL) cannot be validated - fail closed
        if (host == null) {
            throw new SsrfValidationException("Invalid registry hostname");
        }

        // Check localhost variations
        if (LOCALHOST_NAMES.contains(host)) {
            throw new SsrfValidationException("Access to localhost is not allowed: " + host);
        }

        // Resolve the host to IP address(es) and validate each
        try {
            final InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress addr : addresses) {
                validateIpAddress(addr);
            }
        }
        catch (UnknownHostException e) {
            // Fail closed - reject hosts that cannot be resolved
            throw new SsrfValidationException("Unable to resolve host: " + host);
        }
    }

    /**
     * Extracts the hostname from a registry string
     */
    private static String extractHostname(String host) {
        if (host.startsWith("http://") || host.startsWith("https://")) {
            try {
                return new URI(host).getHost();
            }
            catch (URISyntaxException ignored) {
                return host;
            }
        }
        // Handle bracketed IPv6 with optional port: [::1]:8080
        if (host.startsWith("[")) {
            final int closeBracket = host.indexOf(']');
            if (closeBracket > 0) {
                return host.substring(1, closeBracket);
            }
        }
        // Strip port from bare host:port (e.g. 192.168.1.1:5000)
        // Only when there is exactly one colon (not IPv6 which has multiple)
        final int colonIdx = host.lastIndexOf(':');
        if (colonIdx > 0 && host.indexOf(':') == colonIdx) {
            return host.substring(0, colonIdx);
        }
        return host;
    }

    /**
     * Validates an InetAddress to ensure it's not a private or internal address
     */
    private static void validateIpAddress(InetAddress address) {
        final String ip = address.getHostAddress();

        // Check metadata service IPs first (before link-local, for a specific error message)
        if (METADATA_IPS.contains(ip)) {
            log.debug("SSRF validation rejected cloud metadata service IP: {}", ip);
            throw new SsrfValidationException("Invalid registry hostname");
        }

        // The wildcard address (e.g. "0", "0.0.0.0", "::") connects to the local host
        if (address.isAnyLocalAddress()) {
            log.debug("SSRF validation rejected wildcard address: {}", ip);
            throw new SsrfValidationException("Invalid registry hostname");
        }

        if (address.isLoopbackAddress()) {
            log.debug("SSRF validation rejected loopback address: {}", ip);
            throw new SsrfValidationException("Invalid registry hostname");
        }

        if (address.isLinkLocalAddress()) {
            log.debug("SSRF validation rejected link-local address: {}", ip);
            throw new SsrfValidationException("Invalid registry hostname");
        }

        if (address.isSiteLocalAddress()) {
            log.debug("SSRF validation rejected private IP address: {}", ip);
            throw new SsrfValidationException("Invalid registry hostname");
        }

        final Optional<Ipv4Range> specialPurposeRange = specialPurposeIpv4Range(address);
        if (specialPurposeRange.isPresent()) {
            log.debug("SSRF validation rejected {} IP: {}", specialPurposeRange.get().name(), ip);
            throw new SsrfValidationException("Invalid registry hostname");
        }

        // Check for IPv6 unique local addresses (fc00::/7)
        if (address instanceof Inet6Address) {
            final byte[] bytes = address.getAddress();
            if ((bytes[0] & 0xfe) == 0xfc) {
                log.debug("SSRF validation rejected IPv6 unique local address: {}", ip);
                throw new SsrfValidationException("Invalid registry hostname");
            }
        }

        // An IPv6 address embedding an internal IPv4 address reaches that IPv4 address
        embeddedIpv4Address(address).ifPresent(SsrfValidator::validateIpAddress);
    }

    private static Optional<InetAddress> embeddedIpv4Address(InetAddress address) {
        if (!(address instanceof Inet6Address)) {
            return Optional.empty();
        }
        final byte[] bytes = address.getAddress();
        if (hasPrefix(bytes, IPV4_COMPATIBLE_PREFIX) || hasPrefix(bytes, IPV4_TRANSLATED_PREFIX) || hasPrefix(bytes, NAT64_PREFIX)) {
            return Optional.of(ipv4At(bytes, 12));
        }
        if (hasPrefix(bytes, SIX_TO_FOUR_PREFIX)) {
            return Optional.of(ipv4At(bytes, SIX_TO_FOUR_PREFIX.length));
        }
        return Optional.empty();
    }

    private static boolean hasPrefix(byte[] bytes, byte[] prefix) {
        return Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static InetAddress ipv4At(byte[] bytes, int offset) {
        try {
            return InetAddress.getByAddress(Arrays.copyOfRange(bytes, offset, offset + IPV4_LENGTH));
        }
        catch (UnknownHostException e) {
            // Unreachable: getByAddress only throws for an address that is not 4 or 16 bytes long
            throw new IllegalStateException("Invalid embedded IPv4 address", e);
        }
    }

    private static Optional<Ipv4Range> specialPurposeIpv4Range(InetAddress address) {
        if (!(address instanceof Inet4Address)) {
            return Optional.empty();
        }
        final int ip = ByteBuffer.wrap(address.getAddress()).getInt();
        return SPECIAL_PURPOSE_IPV4_RANGES.stream().filter(range -> range.contains(ip)).findFirst();
    }

    private record Ipv4Range(String name, int network, int mask) {

        static Ipv4Range of(String name, String cidr) {
            final String[] parts = cidr.split("/");
            final int prefixLength = Integer.parseInt(parts[1]);
            if (prefixLength < 1 || prefixLength > 32) {
                throw new IllegalArgumentException("Invalid IPv4 prefix length in " + cidr);
            }
            final int mask = -1 << (32 - prefixLength);
            final int network = ByteBuffer.wrap(ipv4Literal(parts[0]).getAddress()).getInt();
            if ((network & mask) != network) {
                throw new IllegalArgumentException("IPv4 range has host bits set: " + cidr);
            }
            return new Ipv4Range(name, network, mask);
        }

        boolean contains(int ip) {
            return (ip & mask) == network;
        }

        private static InetAddress ipv4Literal(String literal) {
            try {
                final InetAddress address = InetAddress.getByName(literal);  // a literal, so no DNS lookup
                if (!(address instanceof Inet4Address)) {
                    throw new IllegalArgumentException("Not an IPv4 literal: " + literal);
                }
                return address;
            }
            catch (UnknownHostException e) {
                throw new IllegalArgumentException("Not an IPv4 literal: " + literal, e);
            }
        }
    }
}
