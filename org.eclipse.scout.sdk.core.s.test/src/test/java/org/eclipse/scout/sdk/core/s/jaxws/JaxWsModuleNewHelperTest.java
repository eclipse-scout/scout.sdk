/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.jaxws;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.eclipse.scout.sdk.core.s.util.maven.IMavenConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * <h3>{@link JaxWsModuleNewHelperTest}</h3>
 *
 * @since 5.2.0
 */
public class JaxWsModuleNewHelperTest {

  private static final String MODULE_FOLDER = "module";

  @Test
  public void testGetParentPomOf(@TempDir Path tempDir) throws IOException {
    assertParentPomPath(tempDir, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><project></project>", IMavenConstants.POM);
    assertParentPomPath(tempDir, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><project><parent></parent></project>", IMavenConstants.POM);
    assertParentPomPath(tempDir, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><project><parent><relativePath></relativePath></parent></project>", null);
    assertParentPomPath(tempDir, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><project><parent><relativePath>../myParentModule</relativePath></parent></project>", "myParentModule/pom.xml");
    assertParentPomPath(tempDir, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><project><parent><relativePath>../myParentModule/</relativePath></parent></project>", "myParentModule/pom.xml");
    assertParentPomPath(tempDir, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><project><parent><relativePath>../myParentModule</relativePath></parent></project>", "myParentModule/pom.xml");
  }

  protected static void assertParentPomPath(Path tempDir, String xml, String expectedPath) throws IOException {
    var dir = Files.createTempDirectory(tempDir, "parentPomTest");
    var pom = dir.resolve(MODULE_FOLDER + '/' + IMavenConstants.POM);
    Files.createDirectories(pom.getParent());
    Files.writeString(pom, xml);
    var result = JaxWsModuleNewHelper.getParentPomOf(pom);
    var relPath = result == null ? null : dir.relativize(result).toString().replace(File.separatorChar, '/');
    assertEquals(expectedPath, relPath);
  }
}
