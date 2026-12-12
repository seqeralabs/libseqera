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

package io.seqera.service.pairing.socket.msg;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.seqera.util.string.StringUtils;

/**
 * Masks the credentials carried by a proxied HTTP message so they cannot reach the logs.
 *
 * @author Munish Chouhan <munish.chouhan@seqera.io>
 */
public class MessageRedact {

    // Set-Cookie is here because a Platform token refresh returns the minted JWT and refresh token in it
    private static final List<String> SENSITIVE_HEADERS = List.of("authorization", "proxy-authorization", "cookie", "set-cookie", "x-registry-auth");

    /** Header names are case-insensitive, so match without regard to case or locale */
    public static boolean isSensitiveHeader(String name) {
        for( String it : SENSITIVE_HEADERS )
            if( it.equalsIgnoreCase(name) )
                return true;
        return false;
    }

    public static Map<String,List<String>> headers(Map<String,List<String>> headers) {
        if( headers==null )
            return null;
        final Map<String,List<String>> result = new LinkedHashMap<>(headers.size());
        for( Map.Entry<String,List<String>> entry : headers.entrySet() ) {
            result.put(entry.getKey(), isSensitiveHeader(entry.getKey())
                    ? redactAll(entry.getValue())
                    : entry.getValue());
        }
        return result;
    }

    private static List<String> redactAll(List<String> values) {
        if( values==null )
            return null;
        final List<String> result = new ArrayList<>(values.size());
        for( String it : values )
            result.add(StringUtils.redact(it));
        return result;
    }

    /**
     * Render the redacted headers for a {@code toString}, in the {@code [name:[value]]} form
     * the Groovy implementation produced, so the log format is unchanged.
     */
    static String format(Map<String,List<String>> headers) {
        final Map<String,List<String>> redacted = headers(headers);
        if( redacted==null )
            return "null";
        if( redacted.isEmpty() )
            return "[:]";
        final StringBuilder result = new StringBuilder("[");
        for( Map.Entry<String,List<String>> entry : redacted.entrySet() ) {
            if( result.length()>1 )
                result.append(", ");
            result.append(entry.getKey()).append(':').append(entry.getValue());
        }
        return result.append(']').toString();
    }

    /** Keep the path readable but mask the query string: a token can be carried as a query param */
    public static String uri(String uri) {
        if( uri==null )
            return null;
        final int p = uri.indexOf('?');
        return p==-1 ? uri : uri.substring(0,p) + '?' + StringUtils.redact(uri.substring(p+1));
    }

}
