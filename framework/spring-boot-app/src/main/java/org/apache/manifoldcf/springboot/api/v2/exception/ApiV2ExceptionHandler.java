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
package org.apache.manifoldcf.springboot.api.v2.exception;

import java.net.URI;
import java.time.Instant;
import org.apache.manifoldcf.core.interfaces.ManifoldCFException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Translates REST API v2 exceptions into RFC 9457 ProblemDetail payloads.
 */
@RestControllerAdvice(basePackages = "org.apache.manifoldcf.springboot.api.v2")
public class ApiV2ExceptionHandler {

  @ExceptionHandler(ApiV2Exception.class)
  public ProblemDetail handleApiV2Exception(final ApiV2Exception ex) {
    final ProblemDetail pd = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
    pd.setTitle(ex.getTitle());
    pd.setType(URI.create("urn:apache:manifoldcf:api:v2:error:" + ex.getStatus().value()));
    pd.setProperty("timestamp", Instant.now().toString());
    return pd;
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleValidationException(final MethodArgumentNotValidException ex) {
    final ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed");
    pd.setTitle("Bad Request");
    pd.setType(URI.create("urn:apache:manifoldcf:api:v2:error:validation"));
    pd.setProperty("timestamp", Instant.now().toString());
    return pd;
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ProblemDetail handleIllegalArgument(final IllegalArgumentException ex) {
    final ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    pd.setTitle("Invalid Request Parameter");
    pd.setType(URI.create("urn:apache:manifoldcf:api:v2:error:400"));
    pd.setProperty("timestamp", Instant.now().toString());
    return pd;
  }

  @ExceptionHandler(ManifoldCFException.class)
  public ProblemDetail handleManifoldCFException(final ManifoldCFException ex) {
    final ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage());
    pd.setTitle("ManifoldCF Engine Error");
    pd.setType(URI.create("urn:apache:manifoldcf:api:v2:error:500"));
    pd.setProperty("timestamp", Instant.now().toString());
    return pd;
  }

  @ExceptionHandler(Exception.class)
  public ProblemDetail handleGenericException(final Exception ex) {
    final ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage());
    pd.setTitle("Internal Server Error");
    pd.setType(URI.create("urn:apache:manifoldcf:api:v2:error:500"));
    pd.setProperty("timestamp", Instant.now().toString());
    return pd;
  }
}
