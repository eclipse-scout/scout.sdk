/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.util;

import static org.eclipse.scout.sdk.core.util.Resources.toSimple;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("IntegrationTest")
public class ResourcesTest {
  @Test
  public void testHttpGet() throws IOException, URISyntaxException {
    var address = "https://eclipse.dev/scout/";
    try (var in = Resources.httpGet(address)) {
      assertTrue(in.read() >= 0);
    }
    try (var in = Resources.openStream(address)) {
      assertTrue(in.read() >= 0);
    }
    var url = new URI(address).toURL();
    try (var in = Resources.openStream(url)) {
      assertTrue(in.read() >= 0);
    }
    try (var in = Resources.httpGet(url)) {
      assertTrue(in.read() >= 0);
    }
  }

  @Test
  public void testToSimple() throws URISyntaxException {
    assertEquals("https://test.ch/scout/index.html", toSimple(new URI("https://test.ch/scout/index.html")));
    assertEquals("https://test.ch/scout/index.html (url shortened)", toSimple(new URI("https://test.ch/scout/index.html?a=b&c=d#xyz")));
  }

  @Test
  public void testFile(@TempDir Path tempDir) throws IOException {
    var content = "test-contentäöu";
    var tempFile = Files.writeString(tempDir.resolve("scout-sdk-ResourcesTest.tmp"), content);
    try (var in = Resources.openStream(tempFile.toUri())) {
      assertEquals(content, new String(in.readAllBytes(), StandardCharsets.UTF_8));
    }
  }

  @Test
  public void testDownload(@TempDir Path tempDir) throws IOException {
    var target = tempDir.resolve("subdir/sub2dir/test-file.tmp");
    Resources.download("https://eclipse.dev/scout/", target);
    assertTrue(Files.isRegularFile(target));
    assertTrue(Files.size(target) > 0);
  }

  @Test
  public void testFailure() {
    // not existing host (connect exception)
    assertThrows(IOException.class, () -> Resources.httpGet("https://www.eclipse.orgggg/scout-not-existing-xyzabc/").close());

    // there is a response (eclipse 404 page), but error status code
    assertThrows(IOException.class, () -> Resources.httpGet("https://eclipsescout.github.io/scout-docs/25.2/whateverxxx-does-not-exist-url").close());
  }
}
