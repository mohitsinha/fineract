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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.apache.fineract.client.models.TemplateCreateRequest;
import org.apache.fineract.client.models.TemplateData;
import org.apache.fineract.client.models.TemplateMapperData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

public class TemplateIntegrationTest extends FeignIntegrationTest {

    @Test
    public void createdTemplateKeepsItsMappersAndCanBeDeleted() {
        String templateName = Utils.uniqueRandomStringGenerator("TEMPLATE_", 6);
        TemplateMapperData mapper = new TemplateMapperData().mapperorder(0).mapperkey("client").mappervalue("clients/{{clientId}}");

        Long id = ok(() -> fineractClient().templates().createTemplate(new TemplateCreateRequest().name(templateName).entity(0).type(0)
                .text("Hello {{client.displayName}}").mappers(List.of(mapper)))).getResourceId();

        TemplateData template = ok(() -> fineractClient().templates().retrieveOneTemplate(id));
        assertEquals(templateName, template.getName());
        assertEquals("client", template.getEntity());
        assertEquals("Document", template.getType());
        assertEquals(List.of(mapper), template.getMappers());

        ok(() -> fineractClient().templates().deleteTemplate(id));

        assertTrue(ok(() -> fineractClient().templates().retrieveAllTemplates((Integer) null, (Integer) null)).stream()
                .noneMatch(t -> id.equals(t.getId())));
    }
}
