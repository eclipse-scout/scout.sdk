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

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;

/**
 * {@link InputStream} implementation that can read from {@link String}, {@link StringBuffer}, {@link StringBuilder} or {@link CharBuffer}.
 * <p>
 * <strong>Note:</strong> Supports {@link #mark(int)} and {@link #reset()}. This class is not thread-safe.
 */
public class CharSequenceInputStream extends InputStream {

  private static final int BUFFER_SIZE = 2048;
  private static final int EOF = -1;
  private static final int NO_MARK = -1;
  private static final int MAX_CHARS_PER_CODE_POINT = 2;

  private final CharsetEncoder m_encoder;
  private final CharBuffer m_cbuf;
  private final ByteBuffer m_bbuf;

  private boolean m_encoded; // all characters have been passed to the encoder
  private boolean m_flushed; // the encoder has written all its bytes to bbuf
  private int m_fillCount; // number of times bbuf has been filled

  private int m_markFillCount; // fill count when the mark was set
  private int m_markBbuf; // position in bbuf

  /**
   * Constructor.
   *
   * @param cs
   *     the input character sequence
   * @param charset
   *     the character set name to use
   * @param bufferSize
   *     the buffer size to use. It is increased if it cannot hold a complete code point (surrogate pair).
   * @throws IllegalArgumentException
   *     if the buffer is not large enough to hold a complete character
   */
  public CharSequenceInputStream(CharSequence cs, Charset charset, int bufferSize) {
    m_encoder = charset.newEncoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE);
    // Ensure that buffer is long enough to hold a complete character
    var maxBytesPerChar = m_encoder.maxBytesPerChar();
    if (bufferSize < maxBytesPerChar) {
      throw new IllegalArgumentException("Buffer size " + bufferSize + " is less than maxBytesPerChar " + maxBytesPerChar);
    }
    //noinspection NumericCastThatLosesPrecision
    var maxBytesPerCodePoint = (int) Math.ceil(maxBytesPerChar * MAX_CHARS_PER_CODE_POINT);
    m_bbuf = ByteBuffer.allocate(Math.max(bufferSize, maxBytesPerCodePoint));
    m_bbuf.flip();
    m_cbuf = CharBuffer.wrap(cs);
    m_markFillCount = NO_MARK;
    m_markBbuf = NO_MARK;
  }

  /**
   * Constructor, calls {@link #CharSequenceInputStream(CharSequence, Charset, int)}.
   *
   * @param cs
   *     the input character sequence
   * @param charset
   *     the character set name to use
   * @param bufferSize
   *     the buffer size to use.
   * @throws IllegalArgumentException
   *     if the buffer is not large enough to hold a complete character
   */
  public CharSequenceInputStream(CharSequence cs, String charset, int bufferSize) {
    this(cs, Charset.forName(charset), bufferSize);
  }

  /**
   * Constructor, calls {@link #CharSequenceInputStream(CharSequence, Charset, int)} with a buffer size of 2048.
   *
   * @param cs
   *     the input character sequence
   * @param charset
   *     the character set name to use
   * @throws IllegalArgumentException
   *     if the buffer is not large enough to hold a complete character
   */
  public CharSequenceInputStream(CharSequence cs, Charset charset) {
    this(cs, charset, BUFFER_SIZE);
  }

  /**
   * Constructor, calls {@link #CharSequenceInputStream(CharSequence, String, int)} with a buffer size of 2048.
   *
   * @param cs
   *     the input character sequence
   * @param charset
   *     the character set name to use
   * @throws IllegalArgumentException
   *     if the buffer is not large enough to hold a complete character
   */
  public CharSequenceInputStream(CharSequence cs, String charset) {
    this(cs, charset, BUFFER_SIZE);
  }

  /**
   * Fills the byte output buffer from the input char buffer.
   *
   * @throws CharacterCodingException
   *     an error encoding data
   */
  private void fillBuffer() throws CharacterCodingException {
    m_bbuf.compact();
    if (!m_encoded) {
      var result = m_encoder.encode(m_cbuf, m_bbuf, true);
      if (result.isError()) {
        result.throwException();
      }
      m_encoded = result.isUnderflow();
    }
    if (m_encoded && !m_flushed) {
      m_flushed = m_encoder.flush(m_bbuf).isUnderflow();
    }
    m_bbuf.flip();
    m_fillCount++;
  }

  @Override
  public int read(byte[] b, int off, int len) throws CharacterCodingException {
    if (len < 0 || (off + len) > Ensure.notNull(b).length) {
      throw new IndexOutOfBoundsException("Array Size=" + b.length +
          ", offset=" + off + ", length=" + len);
    }
    if (len == 0) {
      return 0; // must return 0 for zero length read
    }
    var bytesRead = 0;
    while (len > 0) {
      if (m_bbuf.hasRemaining()) {
        var chunk = Math.min(m_bbuf.remaining(), len);
        m_bbuf.get(b, off, chunk);
        off += chunk;
        len -= chunk;
        bytesRead += chunk;
      }
      else {
        if (m_flushed) {
          break;
        }
        fillBuffer();
      }
    }
    return bytesRead == 0 ? EOF : bytesRead;
  }

  @Override
  public int read() throws CharacterCodingException {
    for (; ; ) {
      if (m_bbuf.hasRemaining()) {
        return m_bbuf.get() & 0xFF;
      }
      if (m_flushed) {
        return EOF;
      }
      fillBuffer();
    }
  }

  @Override
  public int read(byte[] b) throws CharacterCodingException {
    return read(b, 0, b.length);
  }

  @Override
  public long skip(long n) throws CharacterCodingException {
    /*
     * This could be made more efficient by using position to skip within the current buffer.
     */
    long skipped = 0;
    while (n > 0 && read() != EOF) {
      n--;
      skipped++;
    }
    return skipped;
  }

  /**
   * Return an estimate of the number of bytes remaining in the byte stream.
   *
   * @return the count of bytes that can be read without blocking (or returning EOF).
   */
  @Override
  public int available() {
    // The cached entries are in bbuf; since encoding always creates at least one byte
    // per character, we can add the two to get a better estimate (e.g. if bbuf is empty)
    // Note that the previous implementation (2.4) could return zero even though there were
    // encoded bytes still available.
    return m_bbuf.remaining() + m_cbuf.remaining();
  }

  @Override
  public void close() {
    // nop
  }

  /**
   * @param readlimit
   *     max read limit (ignored)
   */
  @Override
  public void mark(int readlimit) {
    m_markFillCount = m_fillCount;
    m_markBbuf = m_bbuf.position();
  }

  /**
   * Resets the stream to the last {@link #mark(int)}. Has no effect if no mark has been set.
   */
  @Override
  public void reset() throws CharacterCodingException {
    if (m_markFillCount == NO_MARK) {
      return;
    }

    // bbuf is re-used: encode again from the beginning until bbuf has the content it had when the mark was set
    m_encoder.reset();
    m_encoded = false;
    m_flushed = false;
    m_fillCount = 0;
    m_cbuf.rewind();
    m_bbuf.position(0).limit(0);
    while (m_fillCount < m_markFillCount) {
      m_bbuf.position(0).limit(0);
      fillBuffer();
    }
    m_bbuf.position(m_markBbuf);
  }

  @Override
  public boolean markSupported() {
    return true;
  }
}
