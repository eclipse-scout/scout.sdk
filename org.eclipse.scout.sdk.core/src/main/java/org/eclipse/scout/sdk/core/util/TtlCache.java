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

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

import org.eclipse.scout.sdk.core.log.SdkLog;

/**
 * Implements a simple {@link Map} like cache whose elements are removed after a certain timeout elapsed.
 * <p>
 * It optionally allows to asynchronously remove old items from the cache even if the cache is not accessed.
 * <p>
 * The cache allows {@code null} for keys and values.
 * <p>
 * This class is thread safe.
 *
 * @param <K>
 *     The key type
 * @param <V>
 *     The value type
 */
public class TtlCache<K, V> {

  private final long m_ttl;
  private final TimeUnit m_timeUnit;
  private final ScheduledExecutorService m_executorService; // may be null
  private final Map<K, TtlCacheEntry<V>> m_cache;
  private final Map<K, KeyLock> m_computeLocks; // guarded by m_cache
  private ScheduledFuture<?> m_cleanupFuture; // may be null
  private int m_clearCount; // guarded by m_cache

  /**
   * Creates a new cache instance.
   *
   * @param ttl
   *     The ttl (time-to-live) for cached items. A ttl <= 0 means the items will stay in the cache forever (no
   *     ttl).
   * @param timeUnit
   *     The {@link TimeUnit} of the ttl. Must not be {@code null}.
   */
  public TtlCache(long ttl, TimeUnit timeUnit) {
    this(ttl, timeUnit, null);
  }

  /**
   * Creates a new cache instance.
   *
   * @param ttl
   *     The ttl (time-to-live) for cached items. A ttl <= 0 means the items will stay in the cache forever (no
   *     ttl).
   * @param timeUnit
   *     The {@link TimeUnit} of the ttl. Must not be {@code null}.
   * @param executorService
   *     An optional {@link ScheduledExecutorService}. If provided it is used to asynchronously remove items whose
   *     ttl has elapsed. May be {@code null}. In that case old items are only removed on next cache access.
   */
  public TtlCache(long ttl, TimeUnit timeUnit, ScheduledExecutorService executorService) {
    m_timeUnit = Ensure.notNull(timeUnit);
    m_executorService = executorService;
    m_ttl = ttl;
    m_cache = new HashMap<>();
    m_computeLocks = new HashMap<>();
  }

  protected static void removeInvalidEntriesOf(Map<?, ? extends TtlCacheEntry<?>> cache) {
    cache.values().removeIf(TtlCacheEntry::elapsed);
  }

  /**
   * Gets the item with given key from the cache.
   *
   * @param key
   *     The key of the item to retrieve. May be {@code null}.
   * @return The cached item for the given key or {@code null} if there is no such item for which the ttl has not
   * elapsed yet.
   */
  public V get(K key) {
    var element = withCacheExec(it -> it.get(key));
    if (element == null) {
      return null;
    }
    return element.m_element;
  }

  /**
   * If the specified key is not already associated with a value, computes its value using the given mapping function
   * and enters it into this cache.
   * <p>
   * If the mapping function throws an exception, the exception is rethrown, and no mapping is recorded.
   * <p>
   * The mapping function is executed at most once at the same time for the same key. Other operations on this cache are
   * not blocked during the computation. If the cache is cleared during the computation, the computed value is returned
   * but not stored.
   * <p>
   * The mapping function may compute other keys of this cache. Such a nested call never waits for other threads. If
   * another thread already computes the same key, the nested call computes the value as well and the value stored first
   * is used.
   *
   * @param key
   *     The key of the item to retrieve. May be {@code null}.
   * @param mappingFunction
   *     the mapping function to compute a value. Must not be {@code null}.
   * @return the current (existing or computed) value associated with the specified key, or {@code null} if the computed
   * value is {@code null}.
   * @throws IllegalArgumentException
   *     if the mappingFunction is {@code null}.
   */
  public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
    Ensure.notNull(mappingFunction);
    var existing = withCacheExec(cache -> cache.get(key));
    if (existing != null) {
      return existing.m_element;
    }

    var computeLock = registerComputeLock(key);
    try {
      return isComputing() ? computeNested(key, mappingFunction, computeLock) : computeExclusive(key, mappingFunction, computeLock);
    }
    finally {
      unregisterComputeLock(key, computeLock);
    }
  }

  private V computeExclusive(K key, Function<? super K, ? extends V> mappingFunction, Lock computeLock) {
    computeLock.lock();
    try {
      return computeAndStoreIfAbsent(key, mappingFunction);
    }
    finally {
      computeLock.unlock();
    }
  }

  /**
   * Computes the value while the current thread already holds a compute lock. It does not wait for the given lock as this
   * could end in a deadlock.
   */
  private V computeNested(K key, Function<? super K, ? extends V> mappingFunction, Lock computeLock) {
    if (computeLock.tryLock()) {
      try {
        return computeAndStoreIfAbsent(key, mappingFunction);
      }
      finally {
        computeLock.unlock();
      }
    }
    return computeAndStoreIfAbsent(key, mappingFunction);
  }

  /**
   * @return {@code true} if the current thread is computing a value of this cache.
   */
  private boolean isComputing() {
    synchronized (m_cache) {
      return m_computeLocks.values().stream().anyMatch(KeyLock::isHeldByCurrentThread);
    }
  }

  private V computeAndStoreIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
    int clearCountBefore;
    synchronized (m_cache) {
      var existing = withCacheExec(cache -> cache.get(key)); // may have been computed while waiting for the lock
      if (existing != null) {
        return existing.m_element;
      }
      clearCountBefore = m_clearCount;
    }

    var computed = mappingFunction.apply(key);
    var newEntry = new TtlCacheEntry<>(computed, getTtl(), getTimeUnit());
    synchronized (m_cache) {
      if (m_clearCount != clearCountBefore) {
        return computed; // may be outdated: do not store
      }
      var current = withCacheExec(cache -> cache.putIfAbsent(key, newEntry));
      return current == null ? computed : current.m_element;
    }
  }

  private KeyLock registerComputeLock(K key) {
    synchronized (m_cache) {
      var lock = m_computeLocks.computeIfAbsent(key, k -> new KeyLock());
      lock.m_numUsers++;
      return lock;
    }
  }

  private void unregisterComputeLock(K key, KeyLock lock) {
    synchronized (m_cache) {
      lock.m_numUsers--;
      if (lock.m_numUsers == 0) {
        m_computeLocks.remove(key);
      }
    }
  }

  /**
   * Associates the given value with the given key probably overwriting (replacing) an existing mapping for the same
   * key.
   *
   * @param key
   *     The key of the item to store. May be {@code null}.
   * @param value
   *     The value of the item to store. May be {@code null}.
   * @return the previous value associated with key, or {@code null} if there was no mapping for key.
   */
  public V put(K key, V value) {
    var previous = withCacheExec(it -> it.put(key, new TtlCacheEntry<>(value, getTtl(), getTimeUnit())));
    if (previous == null) {
      return null;
    }
    return previous.m_element;
  }

  /**
   * Removes all elements from the cache.
   */
  public void clear() {
    synchronized (m_cache) {
      m_cache.clear();
      m_clearCount++;
    }
  }

  /**
   * @return The time-to-live of this cache.
   */
  public long getTtl() {
    return m_ttl;
  }

  /**
   * @return The {@link TimeUnit} of the ttl (see {@link #getTtl()}).
   */
  public TimeUnit getTimeUnit() {
    return m_timeUnit;
  }

  protected <R> R withCacheExec(Function<Map<K, TtlCacheEntry<V>>, R> function) {
    synchronized (m_cache) {
      var cacheHasTtl = getTtl() > 0;
      if (cacheHasTtl) {
        removeInvalidEntriesOf(m_cache); // ensure cache is up-to-date
      }
      var result = function.apply(m_cache);
      if (cacheHasTtl && !m_cache.isEmpty()) {
        scheduleCacheCleanup();
      }
      return result;
    }
  }

  protected void scheduleCacheCleanup() {
    if (m_executorService == null) {
      return;
    }

    if (m_cleanupFuture == null) {
      var delay = Math.min(getTimeUnit().toMillis(getTtl()), Long.MAX_VALUE - 1) + 1;
      try {
        m_cleanupFuture = m_executorService.schedule(() -> withCacheExec(this::afterScheduledCacheCleanup), delay, TimeUnit.MILLISECONDS);
      }
      catch (RejectedExecutionException e) {
        SdkLog.debug("Cache cleanup cannot be scheduled. Old items are removed on next cache access.", e);
      }
    }
  }

  protected Void afterScheduledCacheCleanup(Map<K, TtlCacheEntry<V>> cache) {
    m_cleanupFuture = null;
    SdkLog.debug("{} cleanup executed after {} {}. Remaining cached items: {}.",
        getClass().getSimpleName(), getTtl(), getTimeUnit().toString().toLowerCase(Locale.US), cache.size());
    return null;
  }

  protected static final class TtlCacheEntry<T> {
    private final T m_element;
    private final long m_created;
    private final long m_ttlNanos;

    private TtlCacheEntry(T element, long ttl, TimeUnit timeUnit) {
      m_element = element;
      m_created = System.nanoTime();
      m_ttlNanos = timeUnit.toNanos(ttl);
    }

    boolean elapsed() {
      return System.nanoTime() - m_created > m_ttlNanos;
    }
  }

  private static final class KeyLock extends ReentrantLock {
    private static final long serialVersionUID = 1L;

    private int m_numUsers; // guarded by m_cache
  }
}
