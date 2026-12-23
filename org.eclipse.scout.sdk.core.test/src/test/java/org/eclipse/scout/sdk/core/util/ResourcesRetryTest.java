/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * AI Disclosure: This file was partially AI-generated.
 * The AI-generated portions are made available under CC0-1.0
 * and not subject to the project's licence.
 *
 * SPDX-License-Identifier: EPL-2.0 and CC0-1.0
 */
package org.eclipse.scout.sdk.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLHandshakeException;

import org.eclipse.scout.sdk.core.util.Resources.HttpStatusException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

@SuppressWarnings("resource")
public class ResourcesRetryTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(20);

  private final AtomicInteger m_numRequests = new AtomicInteger();
  private HttpServer m_server;
  private URI m_uri;

  @BeforeEach
  public void startServer() throws IOException {
    m_server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    m_server.start();
    m_uri = URI.create("http://" + m_server.getAddress().getAddress().getHostAddress() + ':' + m_server.getAddress().getPort() + "/");
  }

  @AfterEach
  public void stopServer() {
    m_server.stop(0);
  }

  /**
   * Responds with the given status codes. The last one is used for all further requests.
   */
  private void respondWith(int... statusCodes) {
    m_server.createContext("/", exchange -> {
      var index = Math.min(m_numRequests.getAndIncrement(), statusCodes.length - 1);
      var body = "content".getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(statusCodes[index], body.length);
      try (var out = exchange.getResponseBody()) {
        out.write(body);
      }
    });
  }

  @Test
  public void testRetryOnTemporaryError() throws IOException, InterruptedException {
    respondWith(503, 200);
    try (var in = Resources.doHttpGetWithRetry(m_uri, TIMEOUT, TIMEOUT)) {
      assertEquals("content", new String(in.readAllBytes(), StandardCharsets.UTF_8));
    }
    assertEquals(2, m_numRequests.get());
  }

  @Test
  public void testNoRetryOnPermanentError() {
    respondWith(404);
    var exception = assertThrows(HttpStatusException.class, () -> Resources.httpGet(m_uri));
    assertTrue(exception.getMessage().contains("404"), exception.getMessage());
    assertEquals(1, m_numRequests.get());
  }

  @Test
  public void testNoRetryAfterMaxRetryTime() {
    respondWith(503);
    assertThrows(IOException.class, () -> Resources.doHttpGetWithRetry(m_uri, TIMEOUT, Duration.ZERO));
    assertEquals(1, m_numRequests.get());
  }

  @Test
  public void testIsTemporary() {
    assertTrue(Resources.isTemporary(new IOException("connection reset")));
    assertTrue(Resources.isTemporary(new ConnectException("connection refused")));
    assertTrue(Resources.isTemporary(new SSLHandshakeException("Remote host terminated the handshake")));
    assertFalse(Resources.isTemporary(new UnknownHostException("host")));

    var unresolved = new ConnectException();
    unresolved.initCause(new UnresolvedAddressException());
    assertFalse(Resources.isTemporary(unresolved));

    assertFalse(Resources.isTemporary(new SSLHandshakeException("untrusted", new CertificateException())));

    var cyclic = new ConnectException("a");
    cyclic.initCause(new IOException("b", cyclic));
    assertTrue(Resources.isTemporary(cyclic));
  }
}
