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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import org.eclipse.scout.sdk.core.log.SdkLog;

/**
 * Implements an unbound buffer that buffers elements until there are no new elements being submitted for a certain time
 * ({@link #silentTime()}). When the silent time elapses without a new element being submitted, all buffered elements
 * are asynchronously executed by a processor. Elements that have been handed over to the processor are removed from the
 * buffer.
 *
 * @param <T>
 *     The type of buffered elements
 */
public class DelayedBuffer<T> {

  private final long m_silentTime;
  private final TimeUnit m_silentTimeUnit;
  private final ScheduledExecutorService m_executorService;
  private final boolean m_allowParallelProcessing;
  private final Consumer<List<T>> m_processor;
  private final List<T> m_buffer;
  private final Object m_workLock;
  private final Set<CompletableFuture<Void>> m_unfinishedBatches; // batches that are buffered or being processed. guarded by m_buffer
  private ScheduledFuture<?> m_future; // guarded by m_buffer
  private CompletableFuture<Void> m_latestBatch; // guarded by m_buffer. may be null

  /**
   * Creates a new {@link DelayedBuffer}.
   *
   * @param silentTime
   *     If there are no events for this time, the buffered events are asynchronously executed by the given
   *     processor.
   * @param silentTimeUnit
   *     The {@link TimeUnit} of the silentTime. Must not be {@code null}.
   * @param executorService
   *     The {@link ScheduledExecutorService} to use to asynchronously execute the given processor. Must not be
   *     {@code null}.
   * @param allowParallelProcessing
   *     Specifies if only one processor may run at the same time or if they may run in parallel.
   * @param processor
   *     The processor to handle the buffered events once the silentTime elapsed without new elements being
   *     submitted. Must not be {@code null}.
   */
  public DelayedBuffer(long silentTime, TimeUnit silentTimeUnit, ScheduledExecutorService executorService, boolean allowParallelProcessing, Consumer<List<T>> processor) {
    m_silentTime = silentTime;
    m_silentTimeUnit = Ensure.notNull(silentTimeUnit);
    m_executorService = Ensure.notNull(executorService);
    m_allowParallelProcessing = allowParallelProcessing;
    m_processor = Ensure.notNull(processor);
    m_workLock = new Object();
    m_buffer = new ArrayList<>();
    m_unfinishedBatches = new HashSet<>();
  }

  /**
   * Submits a new element to this buffer.
   *
   * @param element
   *     The new element. May be {@code null}. In that case the {@link #processor()} must be able to handle
   *     {@code null} elements.
   * @throws RejectedExecutionException
   *     if the {@link #executorService()} does not accept new tasks. In that case the element is not added.
   */
  public void submit(T element) {
    synchronized (m_buffer) {
      var newFuture = scheduleNewProcessing(); // first, so that nothing is changed if it is rejected
      cancel(m_future);
      m_future = newFuture;
      if (m_buffer.isEmpty()) {
        m_latestBatch = new CompletableFuture<>();
        m_unfinishedBatches.add(m_latestBatch);
      }
      m_buffer.add(element);
    }
  }

  /**
   * Waits until the ones that are in the buffer at the moment of the invocation of this method are all processed.<br>
   * It does not wait for elements to be processed that are submitted after the call to this method. But such elements
   * may postpone the processing of the ones already buffered.
   *
   * @param timeout
   *     The wait timeout.
   * @param unit
   *     The {@link TimeUnit} of the wait timeout.
   * @throws InterruptedException
   *     if the current thread was interrupted while waiting
   * @throws ExecutionException
   *     if the processor threw an exception
   * @throws TimeoutException
   *     if the wait timed out
   */
  public void awaitAllProcessed(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
    Set<CompletableFuture<Void>> batches;
    synchronized (m_buffer) {
      batches = new HashSet<>(m_unfinishedBatches);
      if (m_latestBatch != null) {
        batches.add(m_latestBatch); // reports the exception if it already failed
      }
    }
    CompletableFuture.allOf(batches.toArray(CompletableFuture[]::new)).get(timeout, unit);
  }

  /**
   * Processes all buffered elements in the calling thread without waiting for the {@link #silentTime()}.
   * Does nothing if the buffer is empty.
   */
  public void processElements() {
    var myWork = getMyWork();
    if (myWork.elements().isEmpty()) {
      return;
    }

    try {
      process(myWork.elements());
      finishBatch(myWork);
      myWork.completion().complete(null);
    }
    catch (Throwable t) { // NOSONAR
      finishBatch(myWork);
      myWork.completion().completeExceptionally(t);
      if (t instanceof CancellationException) {
        SdkLog.debug("Processing of buffered elements has been canceled.", t);
      }
      else {
        SdkLog.error("Error processing buffered elements.", t);
      }
    }
  }

  private void finishBatch(Batch<T> batch) {
    synchronized (m_buffer) {
      m_unfinishedBatches.remove(batch.completion());
    }
  }

  private void process(List<T> elements) {
    if (isAllowParallelProcessing()) {
      processor().accept(elements);
    }
    else {
      synchronized (m_workLock) {
        processor().accept(elements);
      }
    }
  }

  Batch<T> getMyWork() {
    synchronized (m_buffer) {
      // hand elements over to this worker
      var myWork = new Batch<>(new ArrayList<>(m_buffer), m_latestBatch);
      m_buffer.clear();
      return myWork;
    }
  }

  private static void cancel(Future<?> future) {
    if (future == null) {
      return;
    }
    future.cancel(false); // no interrupt. if already started (the delay elapsed): let it complete its work
  }

  private ScheduledFuture<?> scheduleNewProcessing() {
    //noinspection resource
    return executorService().schedule(this::processElements, silentTime(), silentTimeUnit());
  }

  /**
   * @return {@code true} if the {@link #processor()} may be executed in parallel.
   */
  public boolean isAllowParallelProcessing() {
    return m_allowParallelProcessing;
  }

  /**
   * @return The {@link Consumer} that processes the buffered events once the {@link #silentTime()} elapsed. Never
   * returns {@code null}.
   */
  public Consumer<List<T>> processor() {
    return m_processor;
  }

  /**
   * @return The time that needs to elapse without a new element being submitted so that the {@link #processor()} is
   * executed for the buffered elements.
   */
  public long silentTime() {
    return m_silentTime;
  }

  /**
   * @return The {@link TimeUnit} of {@link #silentTime()}. Never returns {@code null}.
   */
  public TimeUnit silentTimeUnit() {
    return m_silentTimeUnit;
  }

  /**
   * @return The {@link ScheduledExecutorService} that is used to asynchronously execute the {@link #processor()}. Never
   * returns {@code null}.
   */
  public ScheduledExecutorService executorService() {
    return m_executorService;
  }

  /**
   * @param elements
   *     The elements to process together.
   * @param completion
   *     Is completed as soon as the elements have been processed. May be {@code null} if there are no elements.
   */
  record Batch<T>(List<T> elements, CompletableFuture<Void> completion) {
  }
}
