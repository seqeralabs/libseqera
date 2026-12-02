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

package io.seqera.data.queue

import io.seqera.data.queue.impl.RedisMessageQueue
import redis.clients.jedis.Jedis
import redis.clients.jedis.JedisPool
import spock.lang.Specification

class RedisMessageQueueLengthTest extends Specification {

    def 'should report the list length, saturating at Integer.MAX_VALUE' () {
        given:
        def conn = Mock(Jedis) { llen('foo') >> LEN }
        def pool = Mock(JedisPool) { getResource() >> conn }
        def target = new RedisMessageQueue()
        target.@pool = pool

        expect:
        target.length('foo') == EXPECTED

        where:
        LEN                     | EXPECTED
        0L                      | 0
        42L                     | 42
        Integer.MAX_VALUE       | Integer.MAX_VALUE
        Integer.MAX_VALUE + 1L  | Integer.MAX_VALUE
        Long.MAX_VALUE          | Integer.MAX_VALUE
    }
}
