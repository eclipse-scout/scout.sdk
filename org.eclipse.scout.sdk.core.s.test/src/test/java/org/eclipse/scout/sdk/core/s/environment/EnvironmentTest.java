/*
 * Copyright (c) 2010, 2027 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.s.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

import org.eclipse.scout.sdk.core.log.ISdkConsoleSpi;
import org.eclipse.scout.sdk.core.log.LogMessage;
import org.eclipse.scout.sdk.core.log.SdkConsole;
import org.eclipse.scout.sdk.core.log.SdkLog;
import org.eclipse.scout.sdk.core.s.testing.context.TestingEnvironment;
import org.junit.jupiter.api.Test;

public class EnvironmentTest {

  @Test
  public void testWaitForUncompletedFutures() {
    IFuture<Void> future1;
    IFuture<Void> future2;

    var threadPool = Executors.newFixedThreadPool(10);

    try (var env = new TestingEnvironment(null, false, false, null) {
      @Override
      protected IFuture<Void> doWriteResource(CharSequence content, Path filePath, IProgress progress, boolean sync) {
        var future = new TimedFuture(1000);
        threadPool.submit(future);
        return future;
      }
    }) {
      future1 = env.writeResourceAsync("Something", Paths.get("test1.txt"), null);
      future2 = env.writeResourceAsync("Else", Paths.get("test2.txt"), null);
    }

    assertTrue(future1.isDone());
    assertTrue(future2.isDone());
  }

  /**
   * The logger of an IDE rethrows cancellations.
   */
  @Test
  public void testAllErrorsAreLoggedIfLoggerThrows() {
    var cancellation = new CancellationException("expected JUnit test exception");
    var errors = Set.of(new IllegalStateException("a", cancellation), new IllegalStateException("b"), new IllegalStateException("c", cancellation));
    var logged = new HashSet<Throwable>();
    var backup = SdkConsole.getConsoleSpi();
    SdkConsole.setConsoleSpi(new ISdkConsoleSpi() {
      @Override
      public boolean isEnabled(Level level) {
        return level.intValue() >= Level.SEVERE.intValue();
      }

      @Override
      public void println(LogMessage message) {
        var throwable = message.firstThrowable().orElseThrow();
        logged.add(throwable);
        if (throwable.getCause() == cancellation) {
          throw cancellation;
        }
      }

      @Override
      public void clear() {
        // nop
      }
    });
    try {
      var env = new TestingEnvironment(null, false, false, null) {
        @Override
        protected IFuture<Void> doWriteResource(CharSequence content, Path filePath, IProgress progress, boolean sync) {
          var error = errors.stream().filter(e -> e.getMessage().contentEquals(content)).findAny().orElseThrow();
          return new FailingFuture(error);
        }
      };
      errors.forEach(e -> env.writeResourceAsync(e.getMessage(), Paths.get(e.getMessage()), null));
      assertSame(cancellation, assertThrows(CancellationException.class, env::close));
      assertEquals(errors, logged);
      env.close(); // the failed futures have been removed
    }
    finally {
      SdkConsole.setConsoleSpi(backup);
    }
  }

  private static class FailingFuture extends SdkFuture<Void> {
    FailingFuture(Throwable error) {
      CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS).execute(() -> doCompletion(false, error, () -> null));
    }
  }

  private static class TimedFuture extends SdkFuture<Void> implements Runnable {
    private final long m_duration;

    TimedFuture(long duration) {
      m_duration = duration;
    }

    @Override
    public void run() {
      try {
        Thread.sleep(m_duration);
      }
      catch (InterruptedException e) {
        SdkLog.warning("Thread sleep was interrupted.", e);
      }
      doCompletion(false, null, () -> null);
    }
  }
}
