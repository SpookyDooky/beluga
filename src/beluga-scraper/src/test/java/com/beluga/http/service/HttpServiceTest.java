package com.beluga.http.service;

import com.beluga.activity_logging.activitiy.RequestActivity;
import com.beluga.activity_logging.event.ActivityEvent;
import com.beluga.http.model.HttpResult;
import com.beluga.http.proxy.model.ProxyConfiguration;
import com.beluga.http.proxy.model.ProxyCredentials;
import com.beluga.http.proxy.provider.ProxyProvider;
import com.beluga.http.user_agent.provider.UserAgentProvider;
import com.beluga.logging.ContextLogger;
import com.beluga.properties.BelugaScraperProperties;
import com.beluga.properties.http.HttpProperties;
import com.beluga.util.TimingService;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okio.Buffer;
import org.instancio.Instancio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPOutputStream;

import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HttpServiceTest {

	private static final String PAGE = "<html><head><title>Test page</title></head><body><p>content</p></body></html>";
	private static final int MAX_BODY_SIZE = 100;
	private static final Duration TIMEOUT = Duration.ofSeconds(1);
	private static final String USER_AGENT = "Beluga-Test/1.0";
	private static final ProxyConfiguration NO_PROXY = new ProxyConfiguration(Proxy.NO_PROXY, null);
	/**
	 * The host does not exist. It is only reachable through the proxy, which receives it as the request target.
	 */
	private static final String TARGET_URL = "http://beluga.test/page";

	@Mock
	private ContextLogger logger;
	@Mock
	private ApplicationEventPublisher applicationEventPublisher;
	@Mock
	private BelugaScraperProperties belugaScraperProperties;
	@Mock
	private UserAgentProvider userAgentProvider;
	@Mock
	private ProxyProvider proxyProvider;

	@Captor
	private ArgumentCaptor<ActivityEvent> activityEventCaptor;

	private MockWebServer server;
	private HttpService httpService;

	@BeforeEach
	void setUp() throws IOException {
		server = new MockWebServer();
		server.start();

		final HttpProperties httpProperties = Instancio.of(HttpProperties.class)
				.set(field(HttpProperties::getTimeout), TIMEOUT)
				.set(field(HttpProperties::getMaxBodySize), DataSize.ofBytes(MAX_BODY_SIZE))
				.create();
		when(belugaScraperProperties.getHttp()).thenReturn(httpProperties);

		httpService = new HttpService(logger, applicationEventPublisher, new TimingService(), belugaScraperProperties, userAgentProvider, proxyProvider);
	}

	@AfterEach
	void tearDown() {
		server.close();
	}

	@Test
	void shouldFetchPage() throws Exception {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(createResponse(200));
		final URL url = server.url("/page").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertEquals(200, httpResult.get().getStatusCode());
		assertEquals(url.toURI(), httpResult.get().getUri());
		assertEquals("text/html; charset=utf-8", httpResult.get().getContentType());
		assertEquals("utf-8", httpResult.get().getCharset());
		assertEquals(PAGE, new String(httpResult.get().getBody(), StandardCharsets.UTF_8));
		assertRequestActivityPublished(url, true);
	}

	@Test
	void shouldReturnFinalUriWhenFollowingRedirects() throws Exception {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.code(302)
				.addHeader("Location", "/page")
				.build());
		server.enqueue(createResponse(200));
		final URL url = server.url("/moved").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertEquals(200, httpResult.get().getStatusCode());
		assertEquals(server.url("/page").url().toURI(), httpResult.get().getUri());
		assertRequestActivityPublished(url, true);
	}

	@ParameterizedTest
	@ValueSource(ints = {
			400,
			404,
			500,
			503
	})
	void shouldNotReturnResultForErrorStatus(final int status) {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(createResponse(status));
		final URL url = server.url("/page").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
	}

	@Test
	void shouldReturnResultWithoutContentTypeWhenHeaderIsMissing() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.body("file content")
				.build());
		final URL url = server.url("/file").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertNull(httpResult.get().getContentType());
		assertNull(httpResult.get().getCharset());
		assertEquals("file content", new String(httpResult.get().getBody(), StandardCharsets.UTF_8));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"text/html",
			"text/html; charset=does-not-exist",
			"text/html; charset="
	})
	void shouldReturnNoCharsetWhenContentTypeHasNoSupportedCharset(final String contentType) {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.addHeader("Content-Type", contentType)
				.body(PAGE)
				.build());
		final URL url = server.url("/page").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertNull(httpResult.get().getCharset());
	}

	@Test
	void shouldReturnResultForContentTypeThatIsNotHtml() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		final Buffer image = new Buffer().write(new byte[]{(byte) 0x89, 'P', 'N', 'G'});
		server.enqueue(new MockResponse.Builder()
				.addHeader("Content-Type", "image/png")
				.body(image)
				.build());
		final URL url = server.url("/image.png").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertEquals("image/png", httpResult.get().getContentType());
		assertArrayEquals(new byte[]{(byte) 0x89, 'P', 'N', 'G'}, httpResult.get().getBody());
	}

	@Test
	void shouldSendUserAgent() throws Exception {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(createResponse(200));
		final URL url = server.url("/page").url();

		httpService.get(url);

		final RecordedRequest recordedRequest = server.takeRequest();
		assertEquals(USER_AGENT, recordedRequest.getHeaders().get("User-Agent"));
	}

	@Test
	void shouldReturnEmptyWhenContentLengthExceedsMaximumBodySize() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.body("a".repeat(MAX_BODY_SIZE + 1))
				.build());
		final URL url = server.url("/large").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
		assertRequestActivityPublished(url, true);
	}

	@Test
	void shouldReturnEmptyWhenChunkedBodyExceedsMaximumBodySize() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.chunkedBody("a".repeat(MAX_BODY_SIZE + 1), 10)
				.build());
		final URL url = server.url("/large").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
		assertRequestActivityPublished(url, true);
	}

	@Test
	void shouldReturnResultWhenBodyHasMaximumBodySize() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.chunkedBody("a".repeat(MAX_BODY_SIZE), 10)
				.build());
		final URL url = server.url("/large").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertEquals(MAX_BODY_SIZE, httpResult.get().getBody().length);
	}

	@Test
	void shouldReturnEmptyWhenBodyIsNotReceivedWithinTimeout() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.body(PAGE)
				.bodyDelay(TIMEOUT.toMillis() * 3, TimeUnit.MILLISECONDS)
				.build());
		final URL url = server.url("/slow").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
		assertRequestActivityPublished(url, false);
	}

	@Test
	void shouldReturnEmptyWhenBodyIsNotCompleteWithinTimeout() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(new MockResponse.Builder()
				.body("a".repeat(20))
				.throttleBody(1, 200, TimeUnit.MILLISECONDS)
				.build());
		final URL url = server.url("/trickle").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
		assertRequestActivityPublished(url, false);
	}

	@Test
	void shouldReturnEmptyWhenConnectionIsRefused() {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		final URL url = closedServerUrl();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
		assertRequestActivityPublished(url, false);
	}

	@Test
	void shouldEncodeUrlWithCharactersThatAreNotAllowedInUri() throws Exception {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		server.enqueue(createResponse(200));
		final URL url = new URL(server.url("/").url(), "page with spaces");

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertEquals("/page%20with%20spaces", server.takeRequest().getTarget());
		assertEquals(server.url("/page%20with%20spaces").url().toURI(), httpResult.get().getUri());
	}

	@Test
	void shouldReturnDecompressedBodyForGzipResponse() throws Exception {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		final Buffer compressedBody = new Buffer();
		try (final GZIPOutputStream gzipOutputStream = new GZIPOutputStream(compressedBody.outputStream())) {
			gzipOutputStream.write(PAGE.getBytes(StandardCharsets.UTF_8));
		}
		server.enqueue(new MockResponse.Builder()
				.addHeader("Content-Encoding", "gzip")
				.body(compressedBody)
				.build());
		final URL url = server.url("/page").url();

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertEquals(PAGE, new String(httpResult.get().getBody(), StandardCharsets.UTF_8));
		assertEquals("gzip", server.takeRequest().getHeaders().get("Accept-Encoding"));
	}

	@Test
	void shouldUseHttpUrlConnectionSoTheTimeoutCoversTheBody() {
		assertEquals("false", System.getProperty("jsoup.useHttpClient"));
	}

	@Test
	void shouldReturnEmptyWhenSchemeIsNotSupported() throws Exception {
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(NO_PROXY);
		final URL url = new URL("ftp://localhost/file");

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
		assertRequestActivityPublished(url, false);
	}

	@Test
	void shouldSendRequestThroughProxy() throws Exception {
		final ProxyConfiguration proxyConfiguration = Instancio.of(ProxyConfiguration.class)
				.set(field(ProxyConfiguration::getProxy), createHttpProxy())
				.set(field(ProxyConfiguration::getCredentials), null)
				.create();
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(proxyConfiguration);
		server.enqueue(createResponse(200));
		final URL url = new URL(TARGET_URL);

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertEquals(url.toURI(), httpResult.get().getUri());
		final RecordedRequest recordedRequest = server.takeRequest();
		assertEquals(TARGET_URL, recordedRequest.getTarget());
		assertEquals("beluga.test", recordedRequest.getHeaders().get("Host"));
	}

	@Test
	void shouldSendProxyCredentialsWhenProxyRequiresAuthentication() throws Exception {
		final ProxyCredentials credentials = Instancio.create(ProxyCredentials.class);
		final ProxyConfiguration proxyConfiguration = Instancio.of(ProxyConfiguration.class)
				.set(field(ProxyConfiguration::getProxy), createHttpProxy())
				.set(field(ProxyConfiguration::getCredentials), credentials)
				.create();
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(proxyConfiguration);
		server.enqueue(new MockResponse.Builder()
				.code(407)
				.addHeader("Proxy-Authenticate", "Basic realm=\"beluga\"")
				.build());
		server.enqueue(createResponse(200));
		final URL url = new URL(TARGET_URL);

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isPresent());
		assertNull(server.takeRequest().getHeaders().get("Proxy-Authorization"));
		final String encodedCredentials = Base64.getEncoder()
				.encodeToString((credentials.getUsername() + ":" + credentials.getPassword()).getBytes(StandardCharsets.UTF_8));
		assertEquals("Basic " + encodedCredentials, server.takeRequest().getHeaders().get("Proxy-Authorization"));
	}

	@Test
	void shouldNotSendProxyCredentialsWhenServerRequiresAuthentication() throws Exception {
		final ProxyConfiguration proxyConfiguration = Instancio.of(ProxyConfiguration.class)
				.set(field(ProxyConfiguration::getProxy), createHttpProxy())
				.create();
		when(userAgentProvider.getUserAgent()).thenReturn(USER_AGENT);
		when(proxyProvider.getProxy()).thenReturn(proxyConfiguration);
		server.enqueue(new MockResponse.Builder()
				.code(401)
				.addHeader("WWW-Authenticate", "Basic realm=\"beluga\"")
				.build());
		final URL url = new URL(TARGET_URL);

		final Optional<HttpResult> httpResult = httpService.get(url);

		assertTrue(httpResult.isEmpty());
		assertEquals(1, server.getRequestCount());
		assertNull(server.takeRequest().getHeaders().get("Authorization"));
	}

	private MockResponse createResponse(final int status) {
		return new MockResponse.Builder()
				.code(status)
				.addHeader("Content-Type", "text/html; charset=utf-8")
				.body(PAGE)
				.build();
	}

	/**
	 * Creates an HTTP proxy that points to the mock server, so the mock server receives the requests as the proxy.
	 */
	private Proxy createHttpProxy() {
		return new Proxy(Proxy.Type.HTTP, new InetSocketAddress(server.getHostName(), server.getPort()));
	}

	/**
	 * Creates a URL for a server that no longer runs, so that connecting to it gets refused.
	 */
	private URL closedServerUrl() {
		final URL url = server.url("/page").url();
		server.close();

		return url;
	}

	private void assertRequestActivityPublished(final URL url,
	                                            final boolean success) {
		verify(applicationEventPublisher).publishEvent(activityEventCaptor.capture());

		final RequestActivity activity = assertInstanceOf(RequestActivity.class, activityEventCaptor.getValue().getActivity());
		assertEquals(url.toString(), activity.getUrl().toString());
		assertEquals(success, activity.isSuccess());
		assertTrue(activity.getDuration() >= 0);
	}
}
