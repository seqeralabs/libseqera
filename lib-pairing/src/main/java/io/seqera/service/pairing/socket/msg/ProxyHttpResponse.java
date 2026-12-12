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
 * Model a remote HTTP response send via WebSocket connection
 *
 * @author Jordi Deu-Pons <jordi@seqera.io>
 */
public class ProxyHttpResponse implements PairingMessage {
    private String msgId;
    private Integer status;
    private String body;
    private Map<String, List<String>> headers;

    public ProxyHttpResponse() {
    }

    public ProxyHttpResponse(String msgId) {
        this.msgId = msgId;
    }

    public ProxyHttpResponse(String msgId, Integer status) {
        this(msgId);
        this.status = status;
    }

    public ProxyHttpResponse(String msgId, Integer status, String body) {
        this(msgId, status);
        this.body = body;
    }

    public ProxyHttpResponse(String msgId, Integer status, String body, Map<String, List<String>> headers) {
        this(msgId, status, body);
        this.headers = headers;
    }

    @Override
    public String getMsgId() {
        return msgId;
    }

    public void setMsgId(String msgId) {
        this.msgId = msgId;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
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
        return "ProxyHttpResponse(msgId:" + msgId + ", status:" + status + ", body:" + StringUtils.redact(body)
                + ", headers:" + MessageRedact.headers(headers) + ")";
    }

    @Override
    public int hashCode() {
        return Objects.hash(msgId, status, body, headers);
    }

    public boolean canEqual(Object other) {
        return other instanceof ProxyHttpResponse;
    }

    @Override
    public boolean equals(Object obj) {
        if( this == obj )
            return true;
        if( !(obj instanceof ProxyHttpResponse that) || !that.canEqual(this) )
            return false;
        return Objects.equals(msgId, that.msgId)
                && Objects.equals(status, that.status)
                && Objects.equals(body, that.body)
                && Objects.equals(headers, that.headers);
    }
}
