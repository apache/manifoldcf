/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.manifoldcf.springboot.api.v2;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.apache.manifoldcf.springboot.api.v2.exception.ApiV2Exception;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConnectionStatusResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceListResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceType;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2Authenticator;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Dedicated REST API v2 controller tests covering all 7 ManifoldCF connection and group resource types.
 */
@SpringBootTest(properties = "manifoldcf.bootstrap.enabled=false")
@AutoConfigureMockMvc
class ConnectionsV2ControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ApiV2Authenticator authenticator;

  @MockitoBean
  private ManifoldCFApiV2Service service;

  private String authHeader;

  @BeforeEach
  void setUp() throws Exception {
    authHeader = "Basic " + Base64.getEncoder().encodeToString("admin:secret".getBytes(StandardCharsets.UTF_8));
    when(authenticator.authenticate("admin", "secret")).thenReturn((tc, cap) -> true);
  }

  @ParameterizedTest
  @EnumSource(ResourceType.class)
  void fullCrudLifecycleWorksForEveryConnectionAndGroupType(final ResourceType type) throws Exception {
    final String base = "/api/v2/" + type.v2Path();
    final Map<String, Object> entity = Map.of("name", "TestEntity");

    when(service.listResources(eq(type), any()))
        .thenReturn(new ResourceListResponse(type.v2Path(), 1, List.of(entity)));
    when(service.createResource(eq(type), anyMap(), any())).thenReturn(entity);
    when(service.getResource(eq(type), eq("TestEntity"), any())).thenReturn(entity);
    when(service.upsertResource(eq(type), eq("TestEntity"), anyMap(), any())).thenReturn(entity);
    doNothing().when(service).deleteResource(eq(type), eq("TestEntity"), any());

    mockMvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, authHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.resourceType").value(type.v2Path()))
        .andExpect(jsonPath("$.count").value(1));

    mockMvc.perform(post(base)
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"TestEntity\"}"))
        .andExpect(status().isCreated())
        .andExpect(header().string(HttpHeaders.LOCATION, base + "/TestEntity"));

    mockMvc.perform(get(base + "/TestEntity").header(HttpHeaders.AUTHORIZATION, authHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("TestEntity"));

    mockMvc.perform(put(base + "/TestEntity")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"description\":\"Updated\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("TestEntity"));

    if (type.supportsStatus()) {
      when(service.getConnectionStatus(eq(type), eq("TestEntity"), any()))
          .thenReturn(new ConnectionStatusResponse("TestEntity", type.v2Path(), "Connection working"));
      mockMvc.perform(get(base + "/TestEntity/status").header(HttpHeaders.AUTHORIZATION, authHeader))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("Connection working"));
    }

    mockMvc.perform(delete(base + "/TestEntity").header(HttpHeaders.AUTHORIZATION, authHeader))
        .andExpect(status().isNoContent());
  }

  @Test
  void conflictAndForbiddenErrorsReturnProblemDetail() throws Exception {
    when(service.createResource(eq(ResourceType.OUTPUT_CONNECTIONS), anyMap(), any()))
        .thenThrow(new ApiV2Exception(HttpStatus.CONFLICT, "Resource Already Exists", "Already exists"));
    doThrow(new ApiV2Exception(HttpStatus.FORBIDDEN, "Forbidden", "Not allowed"))
        .when(service).deleteResource(eq(ResourceType.OUTPUT_CONNECTIONS), eq("Protected"), any());

    mockMvc.perform(post("/api/v2/output-connections")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Dup\"}"))
        .andExpect(status().isConflict())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(409));

    mockMvc.perform(delete("/api/v2/output-connections/Protected").header(HttpHeaders.AUTHORIZATION, authHeader))
        .andExpect(status().isForbidden())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(403));
  }
}
