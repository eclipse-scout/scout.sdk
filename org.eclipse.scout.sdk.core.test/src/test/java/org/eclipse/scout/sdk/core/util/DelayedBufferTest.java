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

import static java.util.Collections.unmodifiableList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;

import org.eclipse.scout.sdk.core.log.ISdkConsoleSpi;
import org.eclipse.scout.sdk.core.log.LogMessage;
import org.eclipse.scout.sdk.core.log.SdkConsole;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated("Replaces the SdkConsole")
public class DelayedBufferTest {

  private static ScheduledExecutorService m_executor;
  private static final long DELAY = 100;

  @BeforeAll
  public static void setup() {
    m_executor = Executors.newScheduledThreadPool(50);
  }

  @Test
  public void testElementsAreBuffered() throws InterruptedException, ExecutionException, TimeoutException {
    var protocolConsumer = new ProtocolConsumer();
    var worker = new DelayedBuffer<>(DELAY, TimeUnit.MILLISECONDS, m_executor, true, protocolConsumer);
    var numElementsToSubmit = 100;
    for (var i = 0; i < numElementsToSubmit; i++) {
      worker.submit(Integer.toString(i));
    }
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    assertEquals(1, protocolConsumer.numInvocations());
    assertEquals(numElementsToSubmit, protocolConsumer.elements().size());
  }

  @Test
  public void testMultipleSubmitsAfterDelay() throws InterruptedException, ExecutionException, TimeoutException {
    var protocolConsumer = new ProtocolConsumer();
    var worker = new DelayedBuffer<>(DELAY, TimeUnit.MILLISECONDS, m_executor, true, protocolConsumer);
    worker.submit("1");
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    worker.submit("2");
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    assertEquals(2, protocolConsumer.numInvocations());
    assertEquals(2, protocolConsumer.elements().size());
  }

  @Test
  public void testProcessElementsDoesNotWaitForSilentTime() {
    var protocolConsumer = new ProtocolConsumer();
    var executor = Executors.newSingleThreadScheduledExecutor();
    try {
      var worker = new DelayedBuffer<>(1, TimeUnit.HOURS, executor, true, protocolConsumer);
      worker.processElements();
      assertEquals(0, protocolConsumer.numInvocations());
      worker.submit("1");
      worker.submit("2");
      worker.processElements();
      worker.processElements();
      assertEquals(1, protocolConsumer.numInvocations());
      assertEquals(2, protocolConsumer.elements().size());
    }
    finally {
      executor.shutdownNow(); // discards the delayed processing
    }
  }

  @Test
  public void testSubmittedWhileWorkerIsBeingExecuted() throws InterruptedException, TimeoutException, ExecutionException {
    var protocolConsumer = new ProtocolConsumer();
    var workerStarted = new CountDownLatch(1);
    var secondElementSubmitted = new CountDownLatch(1);
    var worker = new DelayedBuffer<>(DELAY, TimeUnit.MILLISECONDS, m_executor,  false, protocolConsumer) {
      @Override
      Batch<String> getMyWork() {
        var myWork = super.getMyWork();
        workerStarted.countDown();
        try {
          assertTrue(secondElementSubmitted.await(1, TimeUnit.MINUTES));
        }
        catch (InterruptedException e) {
          throw new SdkException(e);
        }
        return myWork;
      }
    };
    worker.submit("1");
    assertTrue(workerStarted.await(1, TimeUnit.MINUTES));
    worker.submit("2");
    secondElementSubmitted.countDown();
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    assertEquals(2, protocolConsumer.numInvocations());
    assertEquals(2, protocolConsumer.elements().size());
  }

  @Test
  public void testSubmittedBeforeWorkerHasTakenItsItems() throws InterruptedException, TimeoutException, ExecutionException {
    var protocolConsumer = new ProtocolConsumer();
    var workerStarted = new CountDownLatch(1);
    var secondElementSubmitted = new CountDownLatch(1);
    var worker = new DelayedBuffer<>(DELAY, TimeUnit.MILLISECONDS, m_executor,  false, protocolConsumer) {
      @Override
      Batch<String> getMyWork() {
        workerStarted.countDown();
        try {
          assertTrue(secondElementSubmitted.await(1, TimeUnit.MINUTES));
        }
        catch (InterruptedException e) {
          throw new SdkException(e);
        }
        return super.getMyWork();
      }
    };
    worker.submit("1");
    assertTrue(workerStarted.await(1, TimeUnit.MINUTES));
    worker.submit("2");
    secondElementSubmitted.countDown();
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    assertEquals(1, protocolConsumer.numInvocations());
    assertEquals(2, protocolConsumer.elements().size());
  }

  private static class ProtocolConsumer implements Consumer<List<String>> {

    private final List<String> m_elements = new ArrayList<>();
    private final AtomicInteger m_numInvocations = new AtomicInteger();

    @Override
    public void accept(List<String> elements) {
      m_numInvocations.incrementAndGet();
      m_elements.addAll(elements);
    }

    private int numInvocations() {
      return m_numInvocations.get();
    }

    private List<String> elements() {
      return unmodifiableList(m_elements);
    }
  }

  @AfterAll
  public static void cleanup() throws InterruptedException {
    m_executor.shutdown();
    assertTrue(m_executor.awaitTermination(1, TimeUnit.MINUTES));
    m_executor = null;
  }

  @Test
  public void testAwaitWithSubmitInTheMeantime() throws InterruptedException, ExecutionException, TimeoutException {
    var protocolConsumer = new ProtocolConsumer();
    var worker = new DelayedBuffer<>(DELAY, TimeUnit.MILLISECONDS, m_executor, false, protocolConsumer);
    worker.submit("1");
    m_executor.schedule(() -> worker.submit("2"), DELAY / 2, TimeUnit.MILLISECONDS);
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    assertTrue(protocolConsumer.elements().contains("1"));
  }

  @Test
  public void testAwaitWaitsForAllRunningProcessors() throws InterruptedException, ExecutionException, TimeoutException {
    var firstStarted = new CountDownLatch(1);
    var finishFirst = new CountDownLatch(1);
    var firstCompleted = new AtomicBoolean();
    var worker = new DelayedBuffer<String>(1, TimeUnit.MILLISECONDS, m_executor, true, elements -> {
      if (elements.contains("1")) {
        firstStarted.countDown();
        try {
          assertTrue(finishFirst.await(1, TimeUnit.MINUTES));
        }
        catch (InterruptedException e) {
          throw new SdkException(e);
        }
        firstCompleted.set(true);
      }
    });
    worker.submit("1");
    assertTrue(firstStarted.await(1, TimeUnit.MINUTES));
    worker.submit("2");
    assertThrows(TimeoutException.class, () -> worker.awaitAllProcessed(DELAY, TimeUnit.MILLISECONDS));
    finishFirst.countDown();
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    assertTrue(firstCompleted.get());
  }

  @Test
  public void testFailingProcessor() throws InterruptedException, ExecutionException, TimeoutException {
    var exception = new CancellationException("expected JUnit test exception");
    var worker = new DelayedBuffer<String>(1, TimeUnit.MILLISECONDS, m_executor, true, elements -> {
      if (elements.contains("fail")) {
        throw exception;
      }
    });
    worker.submit("fail");
    assertSame(exception, assertThrows(ExecutionException.class, () -> worker.awaitAllProcessed(1, TimeUnit.MINUTES)).getCause());
    assertSame(exception, assertThrows(ExecutionException.class, () -> worker.awaitAllProcessed(1, TimeUnit.MINUTES)).getCause());
    worker.submit("ok");
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
  }

  @Test
  public void testFailingProcessorWithFailingLogger() {
    var exception = new CancellationException("expected JUnit test exception");
    var backup = SdkConsole.getConsoleSpi();
    SdkConsole.setConsoleSpi(new ISdkConsoleSpi() {
      @Override
      public boolean isEnabled(Level level) {
        return true;
      }

      @Override
      public void println(LogMessage message) {
        throw exception;
      }

      @Override
      public void clear() {
        // nop
      }
    });
    try {
      var worker = new DelayedBuffer<String>(1, TimeUnit.MILLISECONDS, m_executor, true, elements -> {
        throw exception;
      });
      worker.submit("fail");
      assertSame(exception, assertThrows(ExecutionException.class, () -> worker.awaitAllProcessed(10, TimeUnit.SECONDS)).getCause());
    }
    finally {
      SdkConsole.setConsoleSpi(backup);
    }
  }

  @Test
  public void testRejectedElementIsNotAdded() throws InterruptedException, ExecutionException, TimeoutException {
    var protocolConsumer = new ProtocolConsumer();
    var executor = Executors.newSingleThreadScheduledExecutor();
    var worker = new DelayedBuffer<>(DELAY, TimeUnit.MILLISECONDS, executor, true, protocolConsumer);
    worker.submit("1");
    executor.shutdown(); // tasks already scheduled are still executed
    assertThrows(RejectedExecutionException.class, () -> worker.submit("2"));
    worker.awaitAllProcessed(1, TimeUnit.MINUTES);
    assertEquals(List.of("1"), protocolConsumer.elements());
  }
}
