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

import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.seqera.util.string.StringUtils;

/**
 * Model a remote HTTP request send via WebSocket connection
 *
 * @author Jordi Deu-Pons <jordi@seqera.io>
 */
public class ProxyHttpRequest implements PairingMessage {
    private String msgId;
    private String method;
    private String uri;
    private String auth;
    private String body;
    private Map<String, List<String>> headers;

    public ProxyHttpRequest() {
    }

    public ProxyHttpRequest(String msgId) {
        this.msgId = msgId;
    }

    public ProxyHttpRequest(String msgId, String method) {
        this(msgId);
        this.method = method;
    }

    public ProxyHttpRequest(String msgId, String method, String uri) {
        this(msgId, method);
        this.uri = uri;
    }

    public ProxyHttpRequest(String msgId, String method, String uri, String auth) {
        this(msgId, method, uri);
        this.auth = auth;
    }

    public ProxyHttpRequest(String msgId, String method, String uri, String auth, String body) {
        this(msgId, method, uri, auth);
        this.body = body;
    }

    public ProxyHttpRequest(String msgId, String method, String uri, String auth, String body, Map<String, List<String>> headers) {
        this(msgId, method, uri, auth, body);
        this.headers = headers;
    }

    @Override
    public String getMsgId() {
        return msgId;
    }

    public void setMsgId(String msgId) {
        this.msgId = msgId;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
    }

    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
    }

    public String getAuth() {
        return auth;
    }

    public void setAuth(String auth) {
        this.auth = auth;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public Map<String, List<String>> getHeaders() {
        return headers;
    }

    public void setHeaders(Map<String, List<String>> headers) {
        this.headers = headers;
    }

    @Override
    public String toString() {
        return "ProxyHttpRequest(msgId:" + msgId + ", method:" + method + ", uri:" + MessageRedact.uri(uri)
                + ", auth:" + StringUtils.redact(auth) + ", body:" + StringUtils.redact(body)
                + ", headers:" + MessageRedact.headers(headers) + ")";
    }

    @Override
    public int hashCode() {
        return Objects.hash(msgId, method, uri, auth, body, headers);
    }

    public boolean canEqual(Object other) {
        return other instanceof ProxyHttpRequest;
    }

    @Override
    public boolean equals(Object obj) {
        if( this == obj )
            return true;
        if( !(obj instanceof ProxyHttpRequest that) || !that.canEqual(this) )
            return false;
        return Objects.equals(msgId, that.msgId)
                && Objects.equals(method, that.method)
                && Objects.equals(uri, that.uri)
                && Objects.equals(auth, that.auth)
                && Objects.equals(body, that.body)
                && Objects.equals(headers, that.headers);
    }
}
