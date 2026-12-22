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

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.scout.sdk.core.log.SdkLog;

/**
 * {@link InputStream} that closes the wrapped stream and throws a {@link HttpTimeoutException} if a single read
 * operation blocks longer than the given timeout. The wrapped stream must abort blocking reads when it is closed.
 */
public final class ReadTimeoutInputStream extends InputStream {

  private final InputStream m_in;
  private final Duration m_timeout;
  private volatile boolean m_timedOut;

  public ReadTimeoutInputStream(InputStream in, Duration timeout) {
    m_in = Ensure.notNull(in);
    m_timeout = Ensure.notNull(timeout);
  }

  @Override
  public int read() throws IOException {
    return readWithTimeout(m_in::read);
  }

  @Override
  public int read(byte[] b, int off, int len) throws IOException {
    return readWithTimeout(() -> m_in.read(b, off, len));
  }

  private int readWithTimeout(IReadOperation operation) throws IOException {
    if (!m_timedOut && m_in.available() > 0) {
      return operation.read(); // does not block
    }

    var readCompleted = new CompletableFuture<Void>();
    readCompleted
        .orTimeout(m_timeout.toMillis(), TimeUnit.MILLISECONDS)
        .whenComplete((result, timeout) -> {
          if (timeout != null) {
            abort();
          }
        });
    try {
      var result = operation.read();
      if (m_timedOut) {
        throw newTimeoutException();
      }
      return result;
    }
    catch (IOException e) {
      if (m_timedOut && !(e instanceof HttpTimeoutException)) {
        var timeoutException = newTimeoutException();
        timeoutException.addSuppressed(e);
        throw timeoutException;
      }
      throw e;
    }
    finally {
      readCompleted.complete(null);
    }
  }

  private void abort() {
    m_timedOut = true;
    try {
      m_in.close();
    }
    catch (IOException e) {
      SdkLog.debug("Error closing stream after timeout.", e);
    }
  }

  private HttpTimeoutException newTimeoutException() {
    return new HttpTimeoutException("No data received within " + m_timeout);
  }

  @Override
  public int available() throws IOException {
    return m_in.available();
  }

  @Override
  public void close() throws IOException {
    m_in.close();
  }

  @FunctionalInterface
  private interface IReadOperation {
    int read() throws IOException;
  }
}
