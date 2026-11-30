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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.core.interfaces.ManifoldCFException;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2AuthenticationFilter;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2Authenticator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Dedicated security tests for {@link ApiV2AuthenticationFilter}.
 */
class ApiV2AuthenticationFilterTest {

  private ApiV2Authenticator authenticator;
  private ApiV2AuthenticationFilter filter;

  @BeforeEach
  void setUp() {
    authenticator = mock(ApiV2Authenticator.class);
    filter = new ApiV2AuthenticationFilter(authenticator, true);
  }

  @Test
  void healthEndpointBypassesAuthentication() throws Exception {
    final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v2/health");
    final MockHttpServletResponse res = new MockHttpServletResponse();
    final MockFilterChain chain = new MockFilterChain();

    filter.doFilter(req, res, chain);
    assertEquals(200, res.getStatus());
    assertNotNull(chain.getRequest());
  }

  @Test
  void missingOrNonBasicHeaderReturns401ProblemDetail() throws Exception {
    for (final String header : new String[]{null, "Bearer some-jwt", "Basic !!!not-base64!!!"}) {
      final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v2/jobs");
      if (header != null) {
        req.addHeader(HttpHeaders.AUTHORIZATION, header);
      }
      final MockHttpServletResponse res = new MockHttpServletResponse();
      final MockFilterChain chain = new MockFilterChain();

      filter.doFilter(req, res, chain);
      assertEquals(401, res.getStatus());
      assertNull(chain.getRequest());
      assertTrue(res.getHeader(HttpHeaders.WWW_AUTHENTICATE).contains("Basic"));
      assertTrue(res.getContentType().contains("application/problem+json"));
    }
  }

  @Test
  void xhrRequestSuppressesWwwAuthenticateChallengeHeaderOn401() throws Exception {
    final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v2/metrics");
    req.addHeader("X-Requested-With", "XMLHttpRequest");
    req.addHeader(HttpHeaders.AUTHORIZATION, basic("admin", "wrong"));
    final MockHttpServletResponse res = new MockHttpServletResponse();
    final MockFilterChain chain = new MockFilterChain();

    filter.doFilter(req, res, chain);
    assertEquals(401, res.getStatus());
    assertNull(chain.getRequest());
    assertNull(res.getHeader(HttpHeaders.WWW_AUTHENTICATE));
    assertTrue(res.getContentType().contains("application/problem+json"));
  }

  @Test
  void emptyUsernameIsRejected() throws Exception {
    final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v2/jobs");
    req.addHeader(HttpHeaders.AUTHORIZATION, basic("", "secret"));
    final MockHttpServletResponse res = new MockHttpServletResponse();
    final MockFilterChain chain = new MockFilterChain();

    filter.doFilter(req, res, chain);
    assertEquals(401, res.getStatus());
    assertNull(chain.getRequest());
  }

  @Test
  void swaggerUiOpenApiAndActuatorMetricsAreProtectedByAuth() throws Exception {
    for (final String path : new String[]{
        "/api/v2/openapi",
        "/api/v2/openapi.yaml",
        "/mcf-api-service/swagger-ui/index.html",
        "/actuator/metrics",
        "/actuator/info"}) {
      final MockHttpServletRequest req = new MockHttpServletRequest("GET", path);
      final MockHttpServletResponse res = new MockHttpServletResponse();
      final MockFilterChain chain = new MockFilterChain();

      filter.doFilter(req, res, chain);
      assertEquals(401, res.getStatus(), "Expected 401 for " + path);
      assertNull(chain.getRequest());
    }
  }

  @Test
  void validBasicCredentialsPopulateAuthorizerAttribute() throws Exception {
    final IAuthorizer auth = (tc, cap) -> true;
    when(authenticator.authenticate("admin", "pass")).thenReturn(auth);

    final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v2/repository-connections");
    req.addHeader(HttpHeaders.AUTHORIZATION, basic("admin", "pass"));
    final MockHttpServletResponse res = new MockHttpServletResponse();
    final MockFilterChain chain = new MockFilterChain();

    filter.doFilter(req, res, chain);
    assertEquals(200, res.getStatus());
    assertNotNull(chain.getRequest());
    assertEquals(auth, req.getAttribute(ApiV2AuthenticationFilter.AUTHORIZER_ATTR));
  }

  @Test
  void backendExceptionFailsClosedWith401() throws Exception {
    when(authenticator.authenticate("admin", "pass")).thenThrow(new ManifoldCFException("DB offline"));

    final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v2/jobs");
    req.addHeader(HttpHeaders.AUTHORIZATION, basic("admin", "pass"));
    final MockHttpServletResponse res = new MockHttpServletResponse();
    final MockFilterChain chain = new MockFilterChain();

    filter.doFilter(req, res, chain);
    assertEquals(401, res.getStatus());
    assertNull(chain.getRequest());
  }

  @Test
  void disabledAuthFilterPassesThrough() throws Exception {
    final ApiV2AuthenticationFilter disabled = new ApiV2AuthenticationFilter(authenticator, false);
    final MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v2/jobs");
    final MockHttpServletResponse res = new MockHttpServletResponse();
    final MockFilterChain chain = new MockFilterChain();

    disabled.doFilter(req, res, chain);
    assertEquals(200, res.getStatus());
    assertNotNull(chain.getRequest());
  }

  private static String basic(final String user, final String pass) {
    return "Basic " + Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
  }
}
