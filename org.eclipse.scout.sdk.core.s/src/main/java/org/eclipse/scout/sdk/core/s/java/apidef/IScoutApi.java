/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.java.apidef;


import org.eclipse.scout.sdk.core.java.apidef.IApiSpecification;

public interface IScoutApi extends IApiSpecification, IScoutAnnotationApi, IScoutInterfaceApi, IScoutAbstractApi, IScoutExtensionApi, IScoutVariousApi {

  boolean REGISTERED = ScoutApi.register();

  default ScoutModelHierarchy hierarchy() {
    return new ScoutModelHierarchy(this);
  }

  /**
   * @return The supported Java major version (e.g. 21 or 25)
   */
  int[] supportedJavaVersions();

  String ecjVersion();
}
