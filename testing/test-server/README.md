# Test server

A small HTTP server to run Beluga jobs against in tests and load tests. It answers every request, on any path, so a job
can use as many URLs as it needs (`/product/1`, `/product/2`, ...). It handles thousands of requests per second and only
needs Python 3.10 or newer, no packages.

```
python3 server.py
```

## Options

| Option | Default | Description |
| --- | --- | --- |
| `--port` | `8090` | Port to listen on. |
| `--host` | `0.0.0.0` | Address to listen on. |
| `--directory <dir>` | | Respond with a random file from this directory instead of the built-in page. |
| `--verbose` | | Log every request, how long it took and its `User-Agent`, instead of the summary every second. |
| `--rate-limit <n>` | | Answer `429 Too Many Requests` with `Retry-After: 1` above `n` requests per second. |
| `--error-rate <fraction>` | `0` | Let this fraction of requests fail, e.g. `0.05`: each failure is a 500, a 503 or a dropped connection. |
| `--latency <ms>` | `0` | Wait a random time before each response: a fixed `100` or a range `50-500`. |
| `--proxy-auth <user:password>` | | Require these Basic credentials from requests that use the server as a proxy. |

Without `--verbose` the server logs, every second, how many requests it handled and how long they took on average:

```
15:38:51 2214 requests/s, 0.42 ms on average
15:38:52 121 requests/s, 0.05 ms on average (17x 500, 14x 503, 19x dropped, 71x 429)
```

Responses that weren't a 200 are listed between brackets.

With `--verbose` it logs every request instead:

```
15:38:51 GET /product/17 200 0.31 ms, User-Agent: Mozilla/5.0 ...
```

Logging every request slows the server down at high rates, so leave `--verbose` off for load tests.

## Responses

By default every response is the same HTML page: one `div.item` with `h1.name`, `p.price`, `a.link` and a description
list `dl.specs`. An item selector of `div.item` with those selectors gives a result for every extraction type except
images.

With `--directory`, every response is a random file from that directory, with a content type based on its extension.
The files are read into memory at startup, so keep the directory to a reasonable size. Subdirectories are ignored.

```
python3 server.py --directory ./pages
```

### Generated product pages

`generate_files.py` writes 500 random product pages to `files/`, which git ignores:

```
python3 generate_files.py            # 500 pages, seed 42
python3 generate_files.py --count 2000 --seed 7
python3 server.py --directory files
```

The same seed always gives the same pages. Every page has one `div.product` with:

| Selector | Content | Attributes |
| --- | --- | --- |
| `div.product` | the item | `id`, `data-sku`, `data-category` |
| `h1.product-name` | product name | |
| `span.price` | price and currency, e.g. `329.43 USD` | `data-currency`, `content` (the price) |
| `span.stock` | `In stock` / `Out of stock` | `data-in-stock` |
| `img.product-image` | | `src`, `alt`, `width`, `height` |
| `p.description` | description | |
| `li.tag` | zero to three tags | `data-tag` |
| `dl.specs` | `Color`, `Weight`, `Rating` | |
| `a.product-link` | link | `href`, `title` |

## Simulating real sites

The options above apply to every request, for example a slow site that rate limits and sometimes fails:

```
python3 server.py --directory files --latency 50-500 --rate-limit 20 --error-rate 0.05
```

A rate limited request is answered right away, without latency. `--latency` and `?delay` add up.

Query parameters change a single request:

- `?delay=<ms>` waits before responding, like a slow site: `/product/1?delay=2000`
- `?status=<code>` responds with another status code: `/product/1?status=429`
- `?redirect=<n>` redirects `n` times (302) before responding: `/product/1?redirect=3`

## As a proxy

The server also works as an HTTP proxy, to test Beluga's proxy configuration. A request that comes through a proxy has
the full URL in it (`GET http://shop.example/product/1`), and the server answers it like any other request, so the
target site doesn't need to exist. Configure it as the proxy in Beluga and use `http://` task URLs:

```
python3 server.py --proxy-auth beluga:secret --verbose
```

- With `--proxy-auth`, a proxied request without the right credentials gets `407 Proxy Authentication Required` with
  a `Proxy-Authenticate` challenge, like a real proxy. Requests that don't use it as a proxy need no credentials.
- `--verbose` logs the proxy user of every proxied request (`via proxy as beluga`), and the summary counts them
  (`120x via proxy`). Run it on several ports to check that Beluga rotates between proxies.
- HTTPS through the proxy (`CONNECT`) isn't supported and gets a `501`.

## Duplicate requests

`GET /__stats` returns how often each URL was requested since the server started, to check that Beluga never scrapes
a URL twice, for example after pausing and resuming an execution or restarting Beluga in the middle of one:

```json
{
  "requests": 500,
  "unique_urls": 499,
  "requested_more_than_once": {
    "/product/42": 2
  }
}
```

Every request counts, also those answered with a 429 or an error, so a retry shows up as well. Requests to `/__stats`
itself aren't counted, rate limited or delayed. Restart the server to start counting from zero.

## Docker

```
cp docker-compose.example.yml docker-compose.yml
docker compose up --build
```

`docker-compose.yml` is git-ignored, so you can change it for your own testing; the example is what's committed.

The image generates the product pages when it's built and serves them on port 8090 (`TEST_SERVER_PORT=8091` to change
it). Change `command` in `docker-compose.yml` to pass other options.

To run Beluga against it in Docker as well, use `../beluga` (see its README). When Beluga runs in Docker and the test
server on the host, use `http://host.docker.internal:8090/...` as the task URLs.
