/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.template.data;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TemplateMapperDataTest {

    private final ObjectMapper objectMapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @ParameterizedTest
    @ValueSource(strings = { //
            "{\"mapperorder\":3,\"mapperkey\":\"loan\",\"mappervalue\":\"loans/1\"}", //
            "{\"mappersorder\":3,\"mapperskey\":\"loan\",\"mappersvalue\":\"loans/1\"}" })
    void readsCurrentAndDocumentedPropertyNames(String json) throws JsonProcessingException {
        TemplateMapperData mapper = objectMapper.readValue(json, TemplateMapperData.class);

        assertThat(mapper).isEqualTo(TemplateMapperData.builder().mapperorder(3).mapperkey("loan").mappervalue("loans/1").build());
    }

    @Test
    void writesOnlyCurrentPropertyNames() throws JsonProcessingException {
        String json = objectMapper.writeValueAsString(TemplateMapperData.builder().mapperorder(3).mapperkey("loan").build());

        assertThat(objectMapper.readTree(json).fieldNames()).toIterable().containsExactlyInAnyOrder("mapperorder", "mapperkey",
                "mappervalue");
    }
}
