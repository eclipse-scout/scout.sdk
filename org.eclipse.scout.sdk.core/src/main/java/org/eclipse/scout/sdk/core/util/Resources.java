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

import static java.net.http.HttpResponse.BodyHandlers.ofInputStream;

import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.net.http.HttpRequest;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import javax.net.ssl.SSLPeerUnverifiedException;

import org.eclipse.scout.sdk.core.log.SdkLog;

/**
 * Contains helper methods to access remote resources.
 */
public final class Resources {

  public static final String PROTOCOL_HTTP = "http";
  public static final String PROTOCOL_HTTPS = "https";

  public static final String HEADER_PRAGMA = "Pragma";
  public static final String HEADER_CACHE_CONTROL = "Cache-Control";
  public static final String HEADER_ACCEPT_ENCODING = "Accept-Encoding";
  public static final String HEADER_CONTENT_ENCODING = "Content-Encoding";

  public static final String ENCODING_GZIP = "gzip";

  private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(58);
  /**
   * No new attempt is started after this time. An attempt already running is not aborted.
   */
  private static final Duration HTTP_MAX_RETRY_TIME = Duration.ofMinutes(1);
  private static final FinalValue<HttpClient> SHARED_HTTP_CLIENT = new FinalValue<>();
  private static final Pattern USER_INFO_PATTERN = Pattern.compile("//.*@");
  private static final Pattern QUERY_AND_FRAGMENT_PATTERN = Pattern.compile("[?#].*");
  @SuppressWarnings({"UnsecureRandomNumberGeneration", "java:S2245"}) // not security relevant
  private static final RandomGenerator SLEEP_TIMEOUT_RANDOM = new Random();

  private Resources() {
  }

  /**
   * Opens a connection to the given {@link URL} and returns the content as {@link InputStream}.
   *
   * @param url
   *     The {@link URL} to connect to. Must not be {@code null}.
   * @return An {@link InputStream} returning the content of the target {@link URL}.
   * @throws IOException
   *     if the connection fails.
   * @throws SdkException
   *     if the url is not valid or the thread is interrupted while waiting for the response.
   */
  public static InputStream openStream(URL url) throws IOException {
    return openStream(toURI(url));
  }

  /**
   * Opens a connection to the given uri and returns the content as {@link InputStream}.
   *
   * @param uri
   *     The uri to connect to. Must be a valid {@link URI} and must not be {@code null}.
   * @return An {@link InputStream} returning the content of the target {@link URI}.
   * @throws IOException
   *     if the connection fails.
   * @throws SdkException
   *     if the uri is not valid or the thread is interrupted while waiting for the response.
   */
  public static InputStream openStream(String uri) throws IOException {
    try {
      return openStream(new URI(uri));
    }
    catch (URISyntaxException e) {
      throw newInvalidUriException(uri, e);
    }
  }

  /**
   * Opens a connection to the given {@link URI} and returns the content as {@link InputStream}.
   *
   * @param uri
   *     The {@link URI} to connect to. Must not be {@code null}.
   * @return An {@link InputStream} returning the content of the target {@link URI}.
   * @throws IOException
   *     if the connection fails.
   * @throws SdkException
   *     if the thread is interrupted while waiting for the response.
   */
  public static InputStream openStream(URI uri) throws IOException {
    var scheme = uri.getScheme();
    if (PROTOCOL_HTTPS.equalsIgnoreCase(scheme) || PROTOCOL_HTTP.equalsIgnoreCase(scheme)) {
      return httpGet(uri);
    }
    return uri.toURL().openStream();
  }

  /**
   * Performs an HTTP GET request to the given {@link URL}.
   *
   * @param url
   *     The {@link URL} to get. Must not be {@code null}.
   * @return An {@link InputStream} returning the content of the body of the HTTP response.
   * @throws IOException
   *     if the connections fails or an error status code is returned by the server.
   * @throws SdkException
   *     if the thread is interrupted while waiting for the response.
   */
  public static InputStream httpGet(URL url) throws IOException {
    return httpGet(toURI(url));
  }

  /**
   * Performs an HTTP GET request to the given uri {@link String}.
   *
   * @param uri
   *     The uri to get. Must be a valid {@link URI} and must not be {@code null}.
   * @return An {@link InputStream} returning the content of the body of the HTTP response.
   * @throws IOException
   *     if the connections fails or an error status code is returned by the server.
   * @throws SdkException
   *     if the uri is invalid or the thread is interrupted while waiting for the response.
   */
  public static InputStream httpGet(String uri) throws IOException {
    try {
      return httpGet(new URI(uri));
    }
    catch (URISyntaxException e) {
      throw newInvalidUriException(uri, e);
    }
  }

  /**
   * Downloads the resource at the given uri into the given target file.
   *
   * @param uri
   *     The uri to get. Must be a valid {@link URI} and must not be {@code null}.
   * @param target
   *     The target file. If the file or its parent directories do not exist, they are created as needed. Existing files are replaced as soon as the download is complete. Must not be {@code null}.
   * @throws IOException
   *     if the file cannot be downloaded or there is an error writing to the file.
   * @throws SdkException
   *     if the uri is invalid or the thread is interrupted while waiting for the response.
   */
  public static void download(String uri, Path target) throws IOException {
    var absoluteTarget = target.toAbsolutePath();
    var tempFile = absoluteTarget.resolveSibling(absoluteTarget.getFileName() + "." + UUID.randomUUID() + ".tmp");
    try (var in = httpGet(uri)) {
      Files.createDirectories(absoluteTarget.getParent());
      Files.copy(in, tempFile);
      Files.move(tempFile, absoluteTarget, StandardCopyOption.REPLACE_EXISTING);
    }
    finally {
      Files.deleteIfExists(tempFile);
    }
  }

  /**
   * Performs an HTTP GET request to the given {@link URI}.
   *
   * @param uri
   *     The {@link URI} to get. Must not be {@code null}.
   * @return An {@link InputStream} returning the content of the body of the HTTP response.
   * @throws IOException
   *     if the connections fails or an error status code is returned by the server.
   * @throws SdkException
   *     if the thread is interrupted while waiting for the response.
   */
  public static InputStream httpGet(URI uri) throws IOException {
    try {
      return doHttpGetWithRetry(uri);
    }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new SdkException("Interrupted while reading from URI {}", toSimple(uri), e);
    }
  }

  static InputStream doHttpGetWithRetry(URI uri) throws IOException, InterruptedException {
    return doHttpGetWithRetry(uri, HTTP_TIMEOUT, HTTP_MAX_RETRY_TIME);
  }

  static InputStream doHttpGetWithRetry(URI uri, Duration timeout, Duration maxRetryTime) throws IOException, InterruptedException {
    var start = System.nanoTime();
    var numAttempts = 7; // several attempts as some resources might be temporary unavailable
    for (var attempt = 1; ; attempt++) {
      IOException exception;
      try {
        return doHttpGet(uri, timeout);
      }
      catch (HttpTimeoutException e) {
        exception = new IOException("HTTP GET timed out for URI " + toSimple(uri), e);
      }
      catch (IOException e) {
        if (!isTemporary(e)) {
          throw e;
        }
        exception = e;
      }
      SdkLog.debug(exception);

      var sleepTime = Duration.ofMillis(getSleepTimeAfterAttempt(attempt));
      var elapsedAfterSleep = Duration.ofNanos(System.nanoTime() - start).plus(sleepTime);
      if (attempt >= numAttempts || elapsedAfterSleep.compareTo(maxRetryTime) > 0) {
        throw exception;
      }
      Thread.sleep(sleepTime); // quick wait between retries
    }
  }

  /**
   * @return {@code true} if the same request may succeed later. {@code false} if the host is unknown, its certificate is
   * not trusted or the server returned a permanent error.
   */
  static boolean isTemporary(IOException exception) {
    if (exception instanceof HttpStatusException e) {
      return e.isTemporary();
    }
    return Stream.iterate(exception, Objects::nonNull, Throwable::getCause)
        .limit(20) // the causes might be cyclic
        .noneMatch(t -> t instanceof UnknownHostException
            || t instanceof UnresolvedAddressException
            || t instanceof CertificateException
            || t instanceof SSLPeerUnverifiedException);
  }

  static long getSleepTimeAfterAttempt(int attempt) {
    var baseTimeout = attempt * 300L;
    var randomOffset = SLEEP_TIMEOUT_RANDOM.nextLong(200);
    return baseTimeout + randomOffset;
  }

  /**
   * @param timeout
   *     The maximum time to wait for the response headers and for each chunk of the body.
   */
  static InputStream doHttpGet(URI uri, Duration timeout) throws IOException, InterruptedException {
    var request = HttpRequest.newBuilder()
        .uri(uri)
        .version(Version.HTTP_2)
        .timeout(timeout)
        .setHeader(HEADER_PRAGMA, "no-cache")
        .setHeader(HEADER_CACHE_CONTROL, "no-cache, max-age=0, must-revalidate")
        .setHeader(HEADER_ACCEPT_ENCODING, ENCODING_GZIP) // support gzip compression
        .GET()
        .build();
    var httpClient = getSharedHttpClient();
    var response = httpClient.send(request, ofInputStream());
    var body = new ReadTimeoutInputStream(response.body(), timeout);
    try {
      var statusCode = response.statusCode();
      if (statusCode < 200 || statusCode > 299) {
        throw new HttpStatusException(statusCode, uri);
      }

      var encoding = response.headers()
          .firstValue(HEADER_CONTENT_ENCODING)
          .orElse("")
          .trim();
      if (ENCODING_GZIP.equalsIgnoreCase(encoding)) {
        return new GZIPInputStream(body);
      }
      return body;
    }
    catch (IOException | RuntimeException e) {
      try {
        body.close(); // releases the connection
      }
      catch (IOException closeException) {
        e.addSuppressed(closeException);
      }
      throw e;
    }
  }

  public static HttpClient getSharedHttpClient() {
    return SHARED_HTTP_CLIENT.computeIfAbsentAndGet(Resources::createHttpClient);
  }

  static HttpClient createHttpClient() {
    var clientBuilder = HttpClient.newBuilder()
        .followRedirects(Redirect.NORMAL)
        .version(Version.HTTP_2)
        .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
        .connectTimeout(Duration.ofSeconds(10));
    var proxySelector = ProxySelector.getDefault();
    var authenticator = Authenticator.getDefault();
    if (proxySelector != null) {
      clientBuilder.proxy(proxySelector);
    }
    if (authenticator != null) {
      clientBuilder.authenticator(authenticator);
    }
    return clientBuilder.build();
  }

  /**
   * @return The {@link String} representation of the given {@link URI} without user info, query and fragment as these
   * parts may contain credentials.
   */
  static String toSimple(URI uri) {
    try {
      var authority = uri.getAuthority();
      if (authority != null) {
        authority = authority.substring(authority.lastIndexOf('@') + 1);
      }
      var shortened = new URI(uri.getScheme(), authority, uri.getPath(), null, null);
      if (shortened.equals(uri)) {
        return uri.toString();
      }
      return shortened + " (url shortened)";
    }
    catch (URISyntaxException e) {
      SdkLog.debug("Cannot simplify uri.", e);
      return uri.getScheme() + "://" + uri.getHost() + " (url shortened)";
    }
  }

  private static SdkException newInvalidUriException(CharSequence uri, URISyntaxException e) {
    // the message of the URISyntaxException contains the full uri including credentials. Therefore, it is not used as cause.
    return new SdkException("Invalid URI: '{}' ({}).", toSimple(uri), e.getReason());
  }

  /**
   * Like {@link #toSimple(URI)} but for a {@link String} that is not a valid {@link URI}.
   */
  static String toSimple(CharSequence invalidUri) {
    var withoutUserInfo = USER_INFO_PATTERN.matcher(invalidUri).replaceFirst("//");
    return QUERY_AND_FRAGMENT_PATTERN.matcher(withoutUserInfo).replaceFirst("");
  }

  static URI toURI(URL url) throws IOException {
    try {
      return url.toURI();
    }
    catch (URISyntaxException e) {
      throw new IOException("URL '" + toSimple(url.toString()) + "' cannot be converted to URI (" + e.getReason() + ").");
    }
  }

  static final class HttpStatusException extends IOException {
    private static final long serialVersionUID = 1L;

    private final int m_statusCode;

    HttpStatusException(int statusCode, URI uri) {
      super("HTTP status code " + statusCode + " received from " + toSimple(uri));
      m_statusCode = statusCode;
    }

    /**
     * @return {@code true} if the same request may succeed later: request timeout, too many requests or a server error.
     */
    boolean isTemporary() {
      return m_statusCode == 408 || m_statusCode == 429 || m_statusCode >= 500;
    }
  }
}
