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

import org.apache.manifoldcf.core.interfaces.AuthFactory;
import org.apache.manifoldcf.core.interfaces.IAuth;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.core.interfaces.IThreadContext;
import org.apache.manifoldcf.core.interfaces.ManifoldCFException;
import org.apache.manifoldcf.core.interfaces.ThreadContextFactory;
import org.springframework.stereotype.Component;

/**
 * Verifies HTTP Basic credentials for REST API v2 against ManifoldCF's configured {@link IAuth}.
 */
@Component
public class ApiV2Authenticator {

  /**
   * Verify API credentials and return an {@link IAuthorizer} bound to the authenticated user,
   * or {@code null} if authentication fails.
   */
  public IAuthorizer authenticate(final String userId, final String password) throws ManifoldCFException {
    if (userId == null || userId.isEmpty() || password == null) {
      return null;
    }
    final IThreadContext tc = ThreadContextFactory.make();
    final IAuth auth = AuthFactory.make(tc);
    if (!auth.verifyAPILogin(userId, password)) {
      return null;
    }
    return (threadContext, capability) -> AuthFactory.make(threadContext).checkCapability(userId, capability);
  }
}
