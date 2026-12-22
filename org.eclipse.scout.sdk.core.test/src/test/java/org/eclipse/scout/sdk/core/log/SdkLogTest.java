/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.log;

import static java.lang.System.lineSeparator;
import static java.time.Instant.ofEpochSecond;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.stream.IntStream;

import org.eclipse.scout.sdk.core.util.Strings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * <h3>{@link SdkLogTest}</h3>
 *
 * @since 5.2.0
 */
public class SdkLogTest {

  private static final String EXPECTED_TIME = "1970-01-01 02:00:00.000 ";

  @BeforeAll
  public static void setup() {
    SdkLog.clock = Clock.fixed(ofEpochSecond(3600), ZoneId.of("Europe/Berlin"));
  }

  @Test
  public void testHandlePlaceholders() {
    assertPlaceholders("a {} b", "a {} b");
    assertPlaceholders("anull12", "a{}{}{}", null, "1", 2);
    assertPlaceholders("1a", "{}a", 1);
    assertPlaceholders("a null b", "a {} b", new Object[]{null});
    assertPlaceholders("a 1 b", "a {} b", 1);
    assertPlaceholders("a 1 b", "a {} b", 1, "notused");
    assertPlaceholders("a testle b", "a {} b", "testle");
    assertPlaceholders("a [] b", "a {} b", new Object[]{new Object[]{}});
    assertPlaceholders("a [1, 2, 3] b", "a {} b", new Object[]{new Object[]{1, 2, 3}});
    assertPlaceholders("a [1, 2, 3] b", "a {} b", new Object[]{new Integer[]{1, 2, 3}});
    assertPlaceholders("a testle b {} c", "a {} b {} c", "testle");
    assertPlaceholders("a [true, false, false] b", "a {} b", new Object[]{new boolean[]{true, false, false}});
    assertPlaceholders("a [40, 41, 2] b", "a {} b", new Object[]{new byte[]{40, 41, 2}});
    assertPlaceholders("a [a, l, d] b", "a {} b", new Object[]{new char[]{'a', 'l', 'd'}});
    assertPlaceholders("a [40, 41, 2] b", "a {} b", new Object[]{new short[]{40, 41, 2}});
    assertPlaceholders("a [40, 41, 2] b", "a {} b", new Object[]{new int[]{40, 41, 2}});
    assertPlaceholders("a [40, 41, 2000000000000000000] b", "a {} b", new Object[]{new long[]{40L, 41L, 2000000000000000000L}});
    assertPlaceholders("a [1.1, 1.002, 300.0] b", "a {} b", new Object[]{new float[]{1.1f, 1.002f, 300.0f}});
    assertPlaceholders("a [11.3, 12.004, 100.0] b", "a {} b", new Object[]{new double[]{11.3, 12.004, 100}});
    assertPlaceholders("a [[[11, 12]], [[13], [14, 15, 16]]] b", "a {} b", new Object[]{new int[][][]{{{11, 12}}, {{13}, {14, 15, 16}}}});
    assertPlaceholders("a false b", "a {} b", false, new Exception(), new Exception());

    var longArgs = IntStream.range(1, 102).toArray();
    var expected = IntStream.rangeClosed(1, 100)
        .mapToObj(Integer::toString)
        .collect(joining(", "));

    assertPlaceholders("a [" + expected + ",...] b", "a {} b", new Object[]{longArgs});
  }

  private static void assertPlaceholders(String expected, String input, Object... args) {
    var tuple = MessageFormatter.arrayFormat(input, args);
    var replaced = tuple.message();
    assertEquals(expected, replaced);

    var expectedNumThrowables = 0L;
    if (args != null) {
      var numReplaced = Math.min(Strings.countMatches(input, MessageFormatter.ARG_REPLACE_PATTERN), args.length);
      expectedNumThrowables = IntStream.range(numReplaced, args.length)
          .filter(i -> args[i] instanceof Throwable)
          .count();
    }
    assertEquals(expectedNumThrowables, tuple.throwables().size());
  }

  @Test
  public void testFormattingTuple() {
    var e = new Exception("err");
    var a = new FormattingTuple("msg", singletonList(e));
    var b = new FormattingTuple("msg", singletonList(e));
    var c = new FormattingTuple("msg", emptyList());

    assertEquals(a.hashCode(), b.hashCode());
    assertEquals(a.toString(), b.toString());
    assertEquals(a, b);
    assertNotEquals(a.hashCode(), c.hashCode());
    assertNotEquals(a.toString(), c.toString());
    assertNotEquals(a, c);
  }

  @Test
  public void testExtractThrowables() {
    assertEquals(0, MessageFormatter.extractThrowables(0).size());
    assertEquals(0, MessageFormatter.extractThrowables(0, (Object[]) null).size());
    assertEquals(0, MessageFormatter.extractThrowables(0, "a", "b", null).size());
    assertEquals(0, MessageFormatter.extractThrowables(4, "a", "b", null).size());
    assertEquals(1, MessageFormatter.extractThrowables(0, "a", "b", new Exception()).size());
    assertEquals(0, MessageFormatter.extractThrowables(3, "a", "b", new Exception()).size());
    assertEquals(1, MessageFormatter.extractThrowables(2, "a", "b", new Exception()).size());
    assertEquals(2, MessageFormatter.extractThrowables(2, "a", "b", new Object[]{new Exception(), new Exception()}).size());
    assertEquals(3, MessageFormatter.extractThrowables(2, "a", "b", new Object[]{new Exception(), new Object[]{new Exception(), new Exception()}}).size());
    assertEquals(3, MessageFormatter.extractThrowables(2, "a", "b", new Object[]{singletonList(new Exception()), Arrays.asList(new Exception(), new Exception())}).size());
  }

  @Test
  public void testParseLevel() {
    assertEquals(SdkLog.DEFAULT_LOG_LEVEL, SdkLog.parseLevel(null));
    assertEquals(SdkLog.DEFAULT_LOG_LEVEL, SdkLog.parseLevel(""));
    assertEquals(SdkLog.DEFAULT_LOG_LEVEL, SdkLog.parseLevel(" "));
    assertEquals(SdkLog.DEFAULT_LOG_LEVEL, SdkLog.parseLevel("\t"));
    assertEquals(Level.SEVERE, SdkLog.parseLevel(Level.SEVERE.getName()));
    assertEquals(SdkLog.DEFAULT_LOG_LEVEL, SdkLog.parseLevel("aa"));
  }

  @Test
  public void testLogOfObjectWithToStringThrowingException() {
    runWithPrivateLogger(Level.WARNING, logContent -> {
      SdkLog.error("Msg: {}", new ClassWithToStringThrowingNpeFixture());
      assertEqualsWithTime("[SEVERE]  Msg: [FAILED toString() of class " + SdkLogTest.class.getName() + '$' + ClassWithToStringThrowingNpeFixture.class.getSimpleName() + ']', logContent.toString());
      SdkConsole.clear();
    });
  }

  @Test
  public void testLog() {
    runWithPrivateLogger(Level.WARNING, logContent -> {
      SdkLog.warning("hello");
      assertEqualsWithTime("[WARNING] hello", logContent.toString());
      assertTrue(SdkLog.isWarningEnabled());
      SdkConsole.clear();

      var exception = new Exception();
      SdkLog.warning("hello {} there", "test", exception);
      assertEqualsWithTime("[WARNING] hello test there" + lineSeparator() + Strings.fromThrowable(exception), logContent.toString());
      SdkConsole.clear();

      SdkLog.error(exception);
      assertEqualsWithTime("[SEVERE]  " + lineSeparator() + Strings.fromThrowable(exception), logContent.toString());
      assertTrue(SdkLog.isErrorEnabled());
      SdkConsole.clear();

      SdkLog.warning(null, (Object[]) null);
      assertEqualsWithTime("[WARNING] ", logContent.toString());
      SdkConsole.clear();

      SdkLog.info("hello");
      assertEquals("", logContent.toString());
      assertFalse(SdkLog.isInfoEnabled());
      SdkConsole.clear();

      SdkLog.log(Level.OFF, "hello");
      assertEquals("", logContent.toString());
      assertFalse(SdkLog.isDebugEnabled());
      SdkConsole.clear();

      assertFalse(SdkLog.isLevelEnabled(null));
      SdkLog.log(null, "hello");
      assertEqualsWithTime("[WARNING] hello", logContent.toString());
      SdkConsole.clear();
    });
  }

  private static void assertEqualsWithTime(String expected, String actual) {
    assertEquals(EXPECTED_TIME + expected, actual);
  }

  private static final class ClassWithToStringThrowingNpeFixture {
    @Override
    public String toString() {
      throw new NullPointerException("NPE of test " + SdkLogTest.class);
    }
  }

  @FunctionalInterface
  private interface ILogTestRunner {
    void run(StringBuilder logContent);
  }

  private static void runWithPrivateLogger(Level initialLevel, ILogTestRunner runnable) {
    var testThread = Thread.currentThread();
    // lock to ensure only one test replaces the console at the same time (in case tests are running in parallel)
    //noinspection SynchronizeOnThis
    synchronized (SdkConsole.class) {
      var backup = SdkConsole.getConsoleSpi();
      var oldLevel = SdkLog.getLogLevel();
      try {
        var logContent = new StringBuilder();
        SdkLog.setLogLevel(initialLevel);
        SdkConsole.setConsoleSpi(new ISdkConsoleSpi() {

          @Override
          public void println(LogMessage msg) {
            if (Thread.currentThread() == testThread) {
              logContent.append(msg.all());
            }
            else {
              backup.println(msg);
            }
          }

          @Override
          public void clear() {
            logContent.delete(0, logContent.length());
          }
        });

        runnable.run(logContent);

      }
      finally {
        SdkLog.setLogLevel(oldLevel);
        SdkConsole.setConsoleSpi(backup);
      }
    }
  }

  @AfterAll
  public static void cleanup() {
    SdkLog.clock = Clock.systemDefaultZone();
  }

  @Test
  public void testSurplusArgumentsThatAreNoThrowables() {
    assertPlaceholders("a", "a", Path.of("/first/second"));
    assertPlaceholders("a", "a", Path.of("relative"));
    assertPlaceholders("a", "a", new Object[]{new int[]{1, 2}});
    var exception = new Exception();
    assertEquals(List.of(exception), MessageFormatter.arrayFormat("a", Path.of("/first/second"), new long[]{1}, List.of("b", exception)).throwables());
  }

  @Test
  public void testLogWithLongLevelName() {
    var level = Level.parse("1234567890"); // the number is also the name of the level
    runWithPrivateLogger(Level.WARNING, logContent -> {
      SdkLog.log(level, "hello");
      assertEqualsWithTime("[1234567890]hello", logContent.toString());
    });
  }

  @Test
  public void testOtherThreadsCanLogWhileConsoleIsPrinting() {
    var otherThreadCompleted = new AtomicBoolean();
    var backup = SdkConsole.getConsoleSpi();
    try (var executor = Executors.newSingleThreadExecutor()) {
      SdkConsole.setConsoleSpi(new ISdkConsoleSpi() {
        @Override
        public void println(LogMessage message) {
          try {
            // corresponds to a console that waits for the UI thread
            executor.submit(SdkLog::isDebugEnabled).get(5, TimeUnit.SECONDS);
            otherThreadCompleted.set(true);
          }
          catch (InterruptedException | ExecutionException | TimeoutException _) {
            otherThreadCompleted.set(false);
          }
        }

        @Override
        public void clear() {
          // nop
        }
      });
      SdkLog.error("hello");
    }
    finally {
      SdkConsole.setConsoleSpi(backup);
    }
    assertTrue(otherThreadCompleted.get());
  }

  @Test
  public void testArgumentWithToStringReturningNull() {
    var arg = new Object() {
      @Override
      public String toString() {
        return null;
      }
    };
    assertPlaceholders("a null b", "a {} b", arg);
    assertPlaceholders("a [null, 1] b", "a {} b", new Object[]{new Object[]{arg, 1}});
  }
}
