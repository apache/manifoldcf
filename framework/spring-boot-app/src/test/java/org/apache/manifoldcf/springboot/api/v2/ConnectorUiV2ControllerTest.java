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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2Authenticator;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.ConnectionUiResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.ConnectionViewResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.JobStageView;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.JobTabDescriptor;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.JobUiResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.JobViewResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Controller tests for {@link org.apache.manifoldcf.springboot.api.v2.controller.ConnectorUiV2Controller}.
 */
@SpringBootTest(properties = "manifoldcf.bootstrap.enabled=false")
@AutoConfigureMockMvc
class ConnectorUiV2ControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ApiV2Authenticator authenticator;

  @MockitoBean
  private ConnectorUiV2Service connectorUiService;

  private String authHeader;

  @BeforeEach
  void setUp() throws Exception {
    authHeader = "Basic " + Base64.getEncoder().encodeToString("admin:secret".getBytes(StandardCharsets.UTF_8));
    when(authenticator.authenticate("admin", "secret")).thenReturn((tc, cap) -> true);
  }

  @Test
  void connectionRenderAndProcessEndpointsReturnConnectorTabs() throws Exception {
    final ConnectionUiResponse rendered = new ConnectionUiResponse(
        "output-connections",
        "org.apache.manifoldcf.agents.output.solr.SolrConnector",
        List.of("Server", "Paths", "Commits"),
        "Server",
        "<script>function checkConfig(){return true;}</script>",
        "<table><tr><td>Server</td></tr></table>",
        Map.of(),
        null);
    when(connectorUiService.renderConnectionUi(
        eq("output-connections"),
        eq("org.apache.manifoldcf.agents.output.solr.SolrConnector"),
        any(), any(), any(), any(), any(), any())).thenReturn(rendered);
    when(connectorUiService.processConnectionUi(
        eq("output-connections"),
        eq("org.apache.manifoldcf.agents.output.solr.SolrConnector"),
        any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(rendered);

    mockMvc.perform(post("/api/v2/connector-ui/connection/render")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"resourceType\":\"output-connections\",\"className\":\"org.apache.manifoldcf.agents.output.solr.SolrConnector\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tabs[0]").value("Server"))
        .andExpect(jsonPath("$.activeTab").value("Server"));

    mockMvc.perform(post("/api/v2/connector-ui/connection/process")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"resourceType\":\"output-connections\",\"className\":\"org.apache.manifoldcf.agents.output.solr.SolrConnector\",\"formFields\":{\"servername\":[\"localhost\"]},\"nextTab\":\"Paths\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tabs.length()").value(3));
  }

  @Test
  void jobRenderAndProcessEndpointsReturnSequencedTabs() throws Exception {
    final JobUiResponse rendered = new JobUiResponse(
        List.of(new JobTabDescriptor("Paths", 0, "repository", "FS")),
        "Paths",
        0,
        "",
        "<table><tr><td>Paths</td></tr></table>",
        Map.of(),
        List.of(),
        List.of("link"),
        null);
    when(connectorUiService.renderJobUi(any(), eq("FS"), any(), any(), any(), any(), any(), any(), any()))
        .thenReturn(rendered);
    when(connectorUiService.processJobUi(any(), eq("FS"), any(), any(), any(), any(), any(), any(), any(), any(), any()))
        .thenReturn(rendered);

    mockMvc.perform(post("/api/v2/connector-ui/job/render")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"repositoryConnectionName\":\"FS\",\"stages\":[]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tabs[0].tabName").value("Paths"))
        .andExpect(jsonPath("$.activeSequenceNumber").value(0));

    mockMvc.perform(post("/api/v2/connector-ui/job/process")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"repositoryConnectionName\":\"FS\",\"stages\":[],\"formFields\":{\"s0_specpath\":[\"/tmp\"]}}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.activeTab").value("Paths"));
  }

  @Test
  void connectionAndJobViewEndpointsReturnNativeReadOnlyHtml() throws Exception {
    when(connectorUiService.viewConnectionUi(eq("repository-connections"), eq("FS"), any(), any(), any()))
        .thenReturn(new ConnectionViewResponse("repository-connections", "FS", "Connection working", "<table><tr><td>FS</td></tr></table>"));
    when(connectorUiService.viewJobUi(eq("42"), any(), any(), any()))
        .thenReturn(new JobViewResponse("42", List.of(new JobStageView(0, "repository", "FS", "<table><tr><td>Paths</td></tr></table>"))));

    mockMvc.perform(post("/api/v2/connector-ui/connection/view")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"resourceType\":\"repository-connections\",\"connectionName\":\"FS\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Connection working"));

    mockMvc.perform(post("/api/v2/connector-ui/job/view")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"jobId\":\"42\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stageViews[0].connectionName").value("FS"));
  }
}
