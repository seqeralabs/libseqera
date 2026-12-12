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

package io.seqera.data.store.state;

import java.util.Objects;

/**
 * Model state store auto increment params
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public class CountParams {

    private final String key;
    private final String field;

    public CountParams() {
        this(null, null);
    }

    public CountParams(String key) {
        this(key, null);
    }

    public CountParams(String key, String field) {
        this.key = key;
        this.field = field;
    }

    public String getKey() {
        return key;
    }

    public String getField() {
        return field;
    }

    public static CountParams of(String key) {
        final int p = key.lastIndexOf('/');
        return p == -1
                ? new CountParams("counters/v1", key)
                : new CountParams(key.substring(0, p), key.substring(p + 1));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof CountParams that))
            return false;
        return Objects.equals(key, that.key) && Objects.equals(field, that.field);
    }

    @Override
    public int hashCode() {
        return Objects.hash(key, field);
    }

    @Override
    public String toString() {
        return getClass().getName() + "(" + key + ", " + field + ")";
    }

}
