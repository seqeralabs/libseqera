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

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reduce a paired service endpoint to one canonical spelling.
 *
 * The pairing store key, the channel routing target and the deny-host check all use this form,
 * so that spellings of the same address differing only in the case of the scheme or host, a
 * default port or a trailing slash resolve to one pairing, instead of letting each spelling be
 * paired, and answered, separately.
 *
 * <p><b>The output of {@link #normalise} is frozen.</b> It is part of persisted identities: the
 * pairing store key here, and the private build id Wave derives from the tenant endpoint. Any
 * change to it, however small, re-keys every existing pairing and shifts every such id. Treat a
 * change as a breaking one and coordinate it with Wave's {@code ContainerHelper.normalisePlatformEndpoint}.
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public class PairingEndpoint {

    private static final Logger log = LoggerFactory.getLogger(PairingEndpoint.class);

    /**
     * Lowercase the scheme and host, drop the default port and any trailing slash. The path keeps
     * its case. Lower-casing uses {@link Locale#ROOT}, so the result does not depend on the JVM
     * default locale (e.g. a Turkish one maps {@code I} to a dotless {@code ı}). Rebuilding the URI also drops any user info, query string and fragment. A value
     * that is not an absolute URL is only trimmed.
     *
     * @param endpoint the endpoint as declared by the client
     * @return the canonical endpoint, or {@code null} when the endpoint is null or empty
     */
    public static String normalise(String endpoint) {
        if( endpoint==null || endpoint.isEmpty() )
            return null;

        final String result = endpoint.trim();
        try {
            final URI uri = new URI(result);
            if( isEmpty(uri.getScheme()) || isEmpty(uri.getHost()) )
                return result;
            final String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            final int port = uri.getPort() == defaultPort0(scheme) ? -1 : uri.getPort();
            final String path = uri.getPath().replaceAll("/+$", "");
            return new URI(scheme, null, uri.getHost().toLowerCase(Locale.ROOT), port, path, null, null).toString();
        }
        catch( URISyntaxException e ) {
            log.debug("Unable to normalise pairing endpoint: '{}' - cause: {}", endpoint, e.getMessage());
            return result;
        }
    }

    private static boolean isEmpty(String value) {
        return value==null || value.isEmpty();
    }

    private static int defaultPort0(String scheme) {
        if( "https".equals(scheme) )
            return 443;
        if( "http".equals(scheme) )
            return 80;
        return -1;
    }
}
