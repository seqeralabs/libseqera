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
 * Model the result object of state auto-increment operation
 *
 * @author Paolo Di Tommaso <paolo.ditommaso@gmail.com>
 */
public class CountResult<V> {

    private final Boolean succeed;
    private final V value;
    private final Integer count;

    public CountResult() {
        this(null, null, null);
    }

    public CountResult(Boolean succeed) {
        this(succeed, null, null);
    }

    public CountResult(Boolean succeed, V value) {
        this(succeed, value, null);
    }

    public CountResult(Boolean succeed, V value, Integer count) {
        this.succeed = succeed;
        this.value = value;
        this.count = count;
    }

    public Boolean getSucceed() {
        return succeed;
    }

    public V getValue() {
        return value;
    }

    public Integer getCount() {
        return count;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof CountResult<?> that))
            return false;
        return Objects.equals(succeed, that.succeed)
                && Objects.equals(value, that.value)
                && Objects.equals(count, that.count);
    }

    @Override
    public int hashCode() {
        return Objects.hash(succeed, value, count);
    }

    @Override
    public String toString() {
        return getClass().getName() + "(" + succeed + ", " + value + ", " + count + ")";
    }

}
