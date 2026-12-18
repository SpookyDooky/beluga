#!/usr/bin/env python3
"""
HTTP server to scrape in tests and load tests. Answers every request, on any path, with a small HTML page, or with a
random file from a directory, so a job can use as many distinct URLs as it needs (/product/1, /product/2, ...).

Built on asyncio with keep-alive connections, so it handles thousands of requests per second on a single core. Only
uses the standard library. See README.md for the options.
"""
import argparse
import asyncio
import base64
import binascii
import json
import mimetypes
import random
import sys
import time
from collections import Counter
from dataclasses import dataclass
from http import HTTPStatus
from pathlib import Path
from urllib.parse import parse_qs, urlencode, urlsplit, urlunsplit

DEFAULT_PAGE = """<!DOCTYPE html>
<html>
<head><title>Test page</title></head>
<body>
  <div class="item">
    <h1 class="name">Test product</h1>
    <p class="price">19.99</p>
    <a class="link" href="/product/1">Product</a>
    <dl class="specs">
      <dt>Color</dt><dd>Blue</dd>
      <dt>Size</dt><dd>M</dd>
    </dl>
  </div>
</body>
</html>
""".encode()
DEFAULT_CONTENT_TYPE = "text/html; charset=utf-8"
STATS_PATH = "/__stats"


class BadRequest(Exception):
    pass


@dataclass
class RequestOptions:
    """What the query parameters of a request ask for."""
    status: HTTPStatus
    delay_ms: int
    redirects: int


class Statistics:
    """Requests handled, their total duration and the responses that weren't 200, since the last report."""

    def __init__(self) -> None:
        self.requests = 0
        self.total_duration_ms = 0.0
        self.other_outcomes: dict[str, int] = {}
        self.proxied = 0

    def add(self, duration_ms: float, outcome: str, proxied: bool) -> None:
        self.requests += 1
        self.total_duration_ms += duration_ms
        if outcome != "200":
            self.other_outcomes[outcome] = self.other_outcomes.get(outcome, 0) + 1
        if proxied:
            self.proxied += 1

    def reset(self) -> None:
        self.requests = 0
        self.total_duration_ms = 0.0
        self.other_outcomes = {}
        self.proxied = 0


class RateLimiter:
    """Allows a number of requests per second, counted per whole second."""

    def __init__(self, requests_per_second: int) -> None:
        self.requests_per_second = requests_per_second
        self.current_second = 0
        self.requests_in_current_second = 0

    def try_acquire(self) -> bool:
        second = int(time.monotonic())
        if second != self.current_second:
            self.current_second = second
            self.requests_in_current_second = 0

        self.requests_in_current_second += 1
        return self.requests_in_current_second <= self.requests_per_second


class TestServer:

    def __init__(self,
                 responses: list[tuple[str, bytes]],
                 verbose: bool,
                 rate_limiter: RateLimiter | None,
                 error_rate: float,
                 latency_ms: tuple[int, int],
                 proxy_credentials: str | None) -> None:
        self.responses = responses
        self.verbose = verbose
        self.rate_limiter = rate_limiter
        self.error_rate = error_rate
        self.latency_ms = latency_ms
        self.proxy_credentials = proxy_credentials
        self.statistics = Statistics()
        # Every request since the server started, by URL, to find URLs that were requested more than once
        self.requests_per_url: Counter[str] = Counter()

    async def handle_connection(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
        try:
            while True:
                request_line = await reader.readline()
                if not request_line:
                    return
                start = time.perf_counter()

                try:
                    method, target, version = request_line.decode("latin-1").split()
                    headers = await read_headers(reader)
                    await reader.readexactly(int(headers.get("content-length", "0")))
                    options = parse_query(target)
                except (ValueError, BadRequest) as error:
                    write_response(writer, HTTPStatus.BAD_REQUEST, "text/plain", str(error).encode(), keep_alive=False)
                    await writer.drain()
                    log(f"400 Bad Request: {error}")
                    return

                # A client sends the full URL, or CONNECT for HTTPS, only to a proxy
                proxied = method == "CONNECT" or target.startswith("http://")
                keep_alive = is_keep_alive(version, headers)

                if not proxied and urlsplit(target).path == STATS_PATH:
                    write_response(writer, HTTPStatus.OK, "application/json", self.stats_json(), keep_alive)
                    await writer.drain()
                    if not keep_alive:
                        return
                    continue

                self.requests_per_url[target] += 1
                outcome = await self.respond(writer, method, target, headers, options, proxied, keep_alive)

                duration_ms = (time.perf_counter() - start) * 1000
                if self.verbose:
                    via_proxy = f", via proxy as {proxy_user(headers) or 'anonymous'}" if proxied else ""
                    log(f"{method} {target} {outcome} {duration_ms:.2f} ms, User-Agent: {headers.get('user-agent', '-')}{via_proxy}")
                else:
                    self.statistics.add(duration_ms, outcome, proxied)

                if outcome == "dropped" or not keep_alive:
                    return
        except (ConnectionError, asyncio.IncompleteReadError):
            # The client closed the connection, which is normal at the end of a test
            pass
        finally:
            writer.close()

    async def respond(self,
                      writer: asyncio.StreamWriter,
                      method: str,
                      target: str,
                      headers: dict[str, str],
                      options: RequestOptions,
                      proxied: bool,
                      keep_alive: bool) -> str:
        """
        Writes the response to a request and returns its outcome: the status code, or "dropped" when the connection
        was closed without a response.
        """
        if method == "CONNECT":
            message = b"HTTPS through the proxy is not supported, use http:// URLs"
            write_response(writer, HTTPStatus.NOT_IMPLEMENTED, "text/plain", message, keep_alive=False)
            await writer.drain()
            return str(HTTPStatus.NOT_IMPLEMENTED.value)

        if proxied and self.proxy_credentials and proxy_credentials(headers) != self.proxy_credentials:
            write_response(writer, HTTPStatus.PROXY_AUTHENTICATION_REQUIRED, "text/plain", b"", keep_alive,
                           {"Proxy-Authenticate": 'Basic realm="test-server"'})
            await writer.drain()
            return str(HTTPStatus.PROXY_AUTHENTICATION_REQUIRED.value)

        # A rate limited site answers right away, without the latency of a real response
        if self.rate_limiter and not self.rate_limiter.try_acquire():
            write_response(writer, HTTPStatus.TOO_MANY_REQUESTS, "text/plain", b"", keep_alive, {"Retry-After": "1"})
            await writer.drain()
            return str(HTTPStatus.TOO_MANY_REQUESTS.value)

        wait_ms = random.randint(*self.latency_ms) + options.delay_ms
        if wait_ms:
            await asyncio.sleep(wait_ms / 1000)

        if options.redirects:
            write_response(writer, HTTPStatus.FOUND, "text/plain", b"", keep_alive,
                           {"Location": redirect_location(target, options.redirects - 1)})
            await writer.drain()
            return str(HTTPStatus.FOUND.value)

        status = options.status
        if random.random() < self.error_rate:
            failure = random.choice(["500", "503", "dropped"])
            if failure == "dropped":
                writer.transport.abort()
                return failure
            status = HTTPStatus(int(failure))

        content_type, body = random.choice(self.responses)
        write_response(writer, status, content_type, b"" if method == "HEAD" else body, keep_alive)
        await writer.drain()
        return str(status.value)

    def stats_json(self) -> bytes:
        requested_more_than_once = {url: count for url, count in self.requests_per_url.most_common() if count > 1}
        return json.dumps({
            "requests": self.requests_per_url.total(),
            "unique_urls": len(self.requests_per_url),
            "requested_more_than_once": requested_more_than_once,
        }, indent=2).encode()

    async def report_statistics(self) -> None:
        while True:
            await asyncio.sleep(1)
            if self.statistics.requests:
                average_ms = self.statistics.total_duration_ms / self.statistics.requests
                details = [f"{count}x {outcome}" for outcome, count in sorted(self.statistics.other_outcomes.items())]
                if self.statistics.proxied:
                    details.append(f"{self.statistics.proxied}x via proxy")
                log(f"{self.statistics.requests} requests/s, {average_ms:.2f} ms on average"
                    + (f" ({', '.join(details)})" if details else ""))
                self.statistics.reset()


async def read_headers(reader: asyncio.StreamReader) -> dict[str, str]:
    headers = {}
    while True:
        line = await reader.readline()
        if line in (b"\r\n", b"\n", b""):
            return headers
        name, separator, value = line.decode("latin-1").partition(":")
        if not separator:
            raise BadRequest(f"Malformed header: {line!r}")
        headers[name.strip().lower()] = value.strip()


def parse_query(target: str) -> RequestOptions:
    query = parse_qs(urlsplit(target).query)
    try:
        return RequestOptions(
            status=HTTPStatus(int(query.get("status", ["200"])[0])),
            delay_ms=int(query.get("delay", ["0"])[0]),
            redirects=int(query.get("redirect", ["0"])[0]),
        )
    except ValueError as error:
        raise BadRequest(f"Invalid status, delay or redirect: {error}") from error


def redirect_location(target: str, remaining_redirects: int) -> str:
    """The same URL with one redirect less, so ?redirect=3 redirects three times before the page."""
    url = urlsplit(target)
    query = parse_qs(url.query)
    if remaining_redirects:
        query["redirect"] = [str(remaining_redirects)]
    else:
        query.pop("redirect")
    return urlunsplit((url.scheme, url.netloc, url.path, urlencode(query, doseq=True), ""))


def proxy_credentials(headers: dict[str, str]) -> str | None:
    """The "user:password" of a Basic Proxy-Authorization header, or None without a valid one."""
    scheme, _, encoded = headers.get("proxy-authorization", "").partition(" ")
    if scheme.lower() != "basic":
        return None
    try:
        return base64.b64decode(encoded, validate=True).decode("utf-8")
    except (binascii.Error, UnicodeDecodeError):
        return None


def proxy_user(headers: dict[str, str]) -> str | None:
    credentials = proxy_credentials(headers)
    return credentials.partition(":")[0] if credentials else None


def is_keep_alive(version: str, headers: dict[str, str]) -> bool:
    connection = headers.get("connection", "").lower()
    if version == "HTTP/1.0":
        return connection == "keep-alive"
    return connection != "close"


def write_response(writer: asyncio.StreamWriter,
                   status: HTTPStatus,
                   content_type: str,
                   body: bytes,
                   keep_alive: bool,
                   extra_headers: dict[str, str] | None = None) -> None:
    head = (
        f"HTTP/1.1 {status.value} {status.phrase}\r\n"
        f"Content-Type: {content_type}\r\n"
        f"Content-Length: {len(body)}\r\n"
        f"Connection: {'keep-alive' if keep_alive else 'close'}\r\n"
        + "".join(f"{name}: {value}\r\n" for name, value in (extra_headers or {}).items())
        + "\r\n"
    )
    writer.write(head.encode("latin-1") + body)


def load_files(directory: Path) -> list[tuple[str, bytes]]:
    """
    Reads every file directly in the directory into memory once, so serving one costs no disk access.
    """
    if not directory.is_dir():
        sys.exit(f"{directory} is not a directory")

    files = []
    for path in sorted(directory.iterdir()):
        if path.is_file():
            content_type = mimetypes.guess_type(path.name)[0] or "application/octet-stream"
            if content_type.startswith("text/"):
                content_type += "; charset=utf-8"
            files.append((content_type, path.read_bytes()))

    if not files:
        sys.exit(f"{directory} contains no files")
    return files


def parse_latency(value: str) -> tuple[int, int]:
    """Parses a latency in milliseconds, either a fixed one ("100") or a range ("50-500")."""
    try:
        minimum, _, maximum = value.partition("-")
        latency = (int(minimum), int(maximum or minimum))
    except ValueError as error:
        raise argparse.ArgumentTypeError(f"expected milliseconds like 100 or 50-500, got {value!r}") from error
    if latency[0] < 0 or latency[0] > latency[1]:
        raise argparse.ArgumentTypeError(f"expected a range from low to high, got {value!r}")
    return latency


def parse_error_rate(value: str) -> float:
    try:
        error_rate = float(value)
    except ValueError as error:
        raise argparse.ArgumentTypeError(f"expected a fraction between 0 and 1, got {value!r}") from error
    if not 0 <= error_rate <= 1:
        raise argparse.ArgumentTypeError(f"expected a fraction between 0 and 1, got {value!r}")
    return error_rate


def log(message: str) -> None:
    print(f"{time.strftime('%H:%M:%S')} {message}", flush=True)


async def main() -> None:
    parser = argparse.ArgumentParser(description="HTTP test server for Beluga")
    parser.add_argument("--host", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=8090)
    parser.add_argument("--directory", type=Path, help="respond with a random file from this directory")
    parser.add_argument("--verbose", action="store_true", help="log every request and how long it took")
    parser.add_argument("--rate-limit", type=int, help="answer 429 above this many requests per second")
    parser.add_argument("--error-rate", type=parse_error_rate, default=0.0,
                        help="fraction of requests that fail with a 500, a 503 or a dropped connection, e.g. 0.05")
    parser.add_argument("--latency", type=parse_latency, default=(0, 0),
                        help="random delay before each response in milliseconds, e.g. 100 or 50-500")
    parser.add_argument("--proxy-auth", metavar="USER:PASSWORD",
                        help="require these Basic credentials from requests that use the server as a proxy")
    arguments = parser.parse_args()

    if arguments.directory:
        responses = load_files(arguments.directory)
        log(f"Serving {len(responses)} files from {arguments.directory}")
    else:
        responses = [(DEFAULT_CONTENT_TYPE, DEFAULT_PAGE)]

    rate_limiter = RateLimiter(arguments.rate_limit) if arguments.rate_limit else None
    test_server = TestServer(responses, arguments.verbose, rate_limiter, arguments.error_rate, arguments.latency,
                             arguments.proxy_auth)
    server = await asyncio.start_server(test_server.handle_connection, arguments.host, arguments.port, backlog=4096)
    log(f"Listening on http://{arguments.host}:{arguments.port}")
    async with server:
        if arguments.verbose:
            await server.serve_forever()
        else:
            await asyncio.gather(server.serve_forever(), test_server.report_statistics())


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        pass
