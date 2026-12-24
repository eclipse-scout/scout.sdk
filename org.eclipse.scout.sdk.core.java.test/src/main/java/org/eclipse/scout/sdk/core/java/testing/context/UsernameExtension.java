/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.java.testing.context;

import static org.eclipse.scout.sdk.core.testing.ExtensionContextUtils.registerCloseAction;

import java.util.Objects;

import org.eclipse.scout.sdk.core.util.CoreUtils;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * <h3>{@link UsernameExtension}</h3>
 * <p>
 * JUnit extension that sets {@value #USERNAME} as username for the current thread.
 *
 * @since 7.1.0
 * @see CoreUtils#setUsernameForThread(String)
 */
public class UsernameExtension implements BeforeAllCallback {

  public static final String USERNAME_KEY = "scout_username";
  public static final String USERNAME = "anonymous";

  @Override
  public void beforeAll(ExtensionContext context) {
    var username = CoreUtils.getUsername();
    //noinspection AccessOfSystemProperties
    var previous = Objects.equals(username, System.getProperty("user.name")) ? null : username; // null: no username set for the thread
    registerCloseAction(context, USERNAME_KEY, () -> CoreUtils.setUsernameForThread(previous));
    CoreUtils.setUsernameForThread(USERNAME);
  }
}
