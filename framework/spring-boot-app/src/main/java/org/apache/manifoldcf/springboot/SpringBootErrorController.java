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
package org.apache.manifoldcf.springboot;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Custom error controller preserving servlet error status codes (such as 403/405 from JSPs
 * whose Content-Type was already set to text/html) without triggering HttpMessageNotWritableException.
 */
@Controller
public class SpringBootErrorController implements ErrorController {

  @RequestMapping("/error")
  public ResponseEntity<?> handleError(final HttpServletRequest request, final HttpServletResponse response) {
    final Object statusObj = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    int code = HttpStatus.INTERNAL_SERVER_ERROR.value();
    if (statusObj instanceof Integer i) {
      code = i;
    } else if (statusObj != null) {
      try {
        code = Integer.parseInt(statusObj.toString());
      } catch (NumberFormatException ignored) {
        // fallback to 500
      }
    }
    final HttpStatus status = HttpStatus.resolve(code) != null
        ? HttpStatus.resolve(code)
        : HttpStatus.INTERNAL_SERVER_ERROR;

    final Object messageObj = request.getAttribute(RequestDispatcher.ERROR_MESSAGE);
    final String detail = (messageObj != null && !messageObj.toString().isBlank())
        ? messageObj.toString()
        : status.getReasonPhrase();

    // Reset any preset JSP Content-Type so Spring can serialize cleanly
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    final ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
    pd.setTitle(status.getReasonPhrase());
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(pd);
  }
}
