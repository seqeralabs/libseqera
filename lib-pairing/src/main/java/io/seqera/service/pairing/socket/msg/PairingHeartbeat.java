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

import java.util.Objects;

/**
 * Model pairing heartbeat message
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public class PairingHeartbeat implements PairingMessage {
    private String msgId;

    public PairingHeartbeat() {
    }

    public PairingHeartbeat(String msgId) {
        this.msgId = msgId;
    }

    @Override
    public String getMsgId() {
        return msgId;
    }

    public void setMsgId(String msgId) {
        this.msgId = msgId;
    }

    @Override
    public String toString() {
        return "PairingHeartbeat(msgId:" + msgId + ")";
    }

    @Override
    public int hashCode() {
        return Objects.hash(msgId);
    }

    public boolean canEqual(Object other) {
        return other instanceof PairingHeartbeat;
    }

    @Override
    public boolean equals(Object obj) {
        if( this == obj )
            return true;
        if( !(obj instanceof PairingHeartbeat that) || !that.canEqual(this) )
            return false;
        return Objects.equals(msgId, that.msgId);
    }
}
