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
package org.apache.manifoldcf.springboot.api.v2.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.apache.manifoldcf.springboot.api.v2.controller.SystemV2Controller;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3.x configuration for Apache ManifoldCF REST API v2.
 */
@Configuration
public class OpenApiV2Config {

  public static final String BASIC_AUTH_SCHEME = "basicAuth";

  @Bean
  public OpenAPI manifoldcfOpenAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Apache ManifoldCF REST API v2")
            .version(SystemV2Controller.resolveVersion())
            .description("Modern RESTful API v2 and declarative Configuration-as-Code interface for Apache ManifoldCF.")
            .contact(new Contact()
                .name("Apache ManifoldCF Community")
                .url("https://manifoldcf.apache.org/"))
            .license(new License()
                .name("Apache License, Version 2.0")
                .url("https://www.apache.org/licenses/LICENSE-2.0")))
        .addSecurityItem(new SecurityRequirement().addList(BASIC_AUTH_SCHEME))
        .components(new Components()
            .addSecuritySchemes(BASIC_AUTH_SCHEME, new SecurityScheme()
                .name(BASIC_AUTH_SCHEME)
                .type(SecurityScheme.Type.HTTP)
                .scheme("basic")
                .description("HTTP Basic Authentication validated against ManifoldCF's configured authenticator.")));
  }
}
