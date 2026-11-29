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

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.apache.manifoldcf.apiservlet.APIServlet;
import org.apache.manifoldcf.authorityservlet.UserACLServlet;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Unified Apache ManifoldCF Spring Boot application (executable WAR).
 * Supports standalone execution via {@code java -jar mcf-spring-boot-app.war}
 * as well as deployment into external Jakarta EE servlet containers (Tomcat, Jetty).
 */
@SpringBootApplication
public class ManifoldCFSpringBootApplication extends SpringBootServletInitializer {

  public static void main(String[] args) {
    SpringApplication.run(ManifoldCFSpringBootApplication.class, args);
  }

  @Override
  protected SpringApplicationBuilder configure(final SpringApplicationBuilder application) {
    return application.sources(ManifoldCFSpringBootApplication.class);
  }

  /**
   * Configures JSTL localization context for Crawler-UI JSPs (matching crawler-ui/WEB-INF/web.xml).
   */
  @Bean
  public ServletContextInitializer crawlerUiJstlInitializer() {
    return servletContext -> servletContext.setInitParameter(
        "jakarta.servlet.jsp.jstl.fmt.localizationContext", "messages");
  }

  /**
   * Backward-compatibility bridge preserving legacy REST API v1 paths (/mcf-api-service/json/* and /api/json/*)
   * without shadowing /api/v2/* or /mcf-api-service/swagger-ui.
   */
  @Bean
  public ServletRegistrationBean<HttpServlet> apiV1JsonBridgeServlet() {
    final APIServlet delegate = new APIServlet();
    final HttpServlet bridge = new HttpServlet() {
      @Override
      protected void service(final HttpServletRequest req, final HttpServletResponse resp)
          throws ServletException, IOException {
        final HttpServletRequest wrapped = new HttpServletRequestWrapper(req) {
          @Override
          public String getPathInfo() {
            final String path = super.getPathInfo();
            return path == null ? "/json" : "/json" + path;
          }
        };
        delegate.service(wrapped, resp);
      }
    };
    ServletRegistrationBean<HttpServlet> registration =
        new ServletRegistrationBean<>(bridge, "/mcf-api-service/json/*", "/api/json/*");
    registration.setName("APIServlet");
    return registration;
  }

  /**
   * Authority service endpoint mounted at both /UserACLs and /mcf-authority-service/UserACLs.
   */
  @Bean
  public ServletRegistrationBean<UserACLServlet> authorityServlet() {
    ServletRegistrationBean<UserACLServlet> registration =
        new ServletRegistrationBean<>(new UserACLServlet(), "/UserACLs", "/mcf-authority-service/UserACLs");
    registration.setName("UserACLServlet");
    return registration;
  }

  @Controller
  class RootRedirectController {

    @GetMapping({"/", "/mcf-crawler-ui", "/mcf-crawler-ui/"})
    public String redirectToCrawlerUi() {
      return "redirect:/index.jsp";
    }

    @GetMapping({"/ui", "/ui/"})
    public String redirectToModernUi() {
      return "redirect:/ui/index.html";
    }

    @GetMapping({"/ui/login", "/ui/login/"})
    public String redirectToModernLogin() {
      return "redirect:/ui/login.html";
    }
  }

  @RestController
  class StatusController {

    @GetMapping("/status")
    public StatusResponse getStatus() {
      return new StatusResponse("ManifoldCF Spring Boot is running", Thread.currentThread().isVirtual());
    }
  }

  public record StatusResponse(String status, boolean virtualThreadsEnabled) {}
}
