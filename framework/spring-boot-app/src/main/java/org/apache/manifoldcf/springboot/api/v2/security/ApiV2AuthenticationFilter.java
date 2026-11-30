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
package org.apache.manifoldcf.springboot.api.v2.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.core.interfaces.ManifoldCFException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces HTTP Basic Authentication on REST API v2 and embedded Swagger UI endpoints.
 * Unauthenticated requests receive HTTP 401 with an RFC 9457 Problem Details payload.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiV2AuthenticationFilter extends OncePerRequestFilter {

  public static final String AUTHORIZER_ATTR = "manifoldcf.api.v2.authorizer";
  public static final String USERNAME_ATTR = "manifoldcf.api.v2.username";

  private final ApiV2Authenticator authenticator;
  private final boolean authEnabled;

  public ApiV2AuthenticationFilter(
      final ApiV2Authenticator authenticator,
      @Value("${manifoldcf.api.v2.auth.enabled:true}") final boolean authEnabled) {
    this.authenticator = authenticator;
    this.authEnabled = authEnabled;
  }

  @Override
  protected boolean shouldNotFilter(final HttpServletRequest request) {
    if (!authEnabled) {
      return true;
    }
    final String path = request.getRequestURI();
    if (path == null) {
      return true;
    }
    // Health endpoints stay open for container liveness/readiness probes
    if (path.equals("/api/v2/health") || path.equals("/actuator/health") || path.startsWith("/actuator/health/")) {
      return true;
    }
    final boolean protectedPath = path.startsWith("/api/v2/")
        || path.equals("/api/v2")
        || path.startsWith("/mcf-api-service/swagger-ui")
        || path.startsWith("/actuator/");
    return !protectedPath;
  }

  @Override
  protected void doFilterInternal(
      final HttpServletRequest request,
      final HttpServletResponse response,
      final FilterChain filterChain) throws ServletException, IOException {

    final boolean suppressChallenge = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"));
    final String authHeader = request.getHeader("Authorization");
    if (authHeader == null || !authHeader.regionMatches(true, 0, "Basic ", 0, 6)) {
      sendUnauthorized(response, "HTTP Basic authentication is required for ManifoldCF REST API v2.", suppressChallenge);
      return;
    }

    try {
      final String base64 = authHeader.substring(6).trim();
      final String decoded = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
      final int colonIndex = decoded.indexOf(':');
      if (colonIndex <= 0) {
        sendUnauthorized(response, "Invalid Basic authentication header.", suppressChallenge);
        return;
      }
      final String userId = decoded.substring(0, colonIndex);
      final String password = decoded.substring(colonIndex + 1);
      final IAuthorizer authorizer = authenticator.authenticate(userId, password);
      if (authorizer == null) {
        sendUnauthorized(response, "Invalid API credentials.", suppressChallenge);
        return;
      }
      request.setAttribute(AUTHORIZER_ATTR, authorizer);
      request.setAttribute(USERNAME_ATTR, userId);
      filterChain.doFilter(request, response);
    } catch (IllegalArgumentException e) {
      sendUnauthorized(response, "Malformed Basic authentication header.", suppressChallenge);
    } catch (ManifoldCFException e) {
      sendUnauthorized(response, "Authentication backend error.", suppressChallenge);
    }
  }

  private void sendUnauthorized(
      final HttpServletResponse response,
      final String detail,
      final boolean suppressChallenge) throws IOException {
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    if (!suppressChallenge) {
      response.setHeader("WWW-Authenticate", "Basic realm=\"ManifoldCF REST API v2\"");
    }
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    final String escaped = detail.replace("\"", "\\\"");
    response.getWriter().write(
        "{\"type\":\"urn:apache:manifoldcf:api:v2:error:401\","
            + "\"title\":\"Unauthorized\","
            + "\"status\":401,"
            + "\"detail\":\"" + escaped + "\"}");
  }
}
