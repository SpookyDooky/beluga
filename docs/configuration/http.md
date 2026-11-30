# HTTP
Beluga retrieves pages and files with HTTP GET requests. Redirects are followed. The properties below control how long
a request may take, how large a response may be and which `User-Agent` header is sent. All of them are optional; the
defaults are used when they are not configured.

# Contents
* [Configuration](#configuration)
  * [beluga.http.timeout](#belugahttptimeout)
  * [beluga.http.max-body-size](#belugahttpmax-body-size)
  * [User agent](#user-agent)
    * [beluga.http.user-agent.fixed.value](#belugahttpuser-agentfixedvalue)
    * [beluga.http.user-agent.rotation.file](#belugahttpuser-agentrotationfile)
    * [beluga.http.user-agent.rotation.strategy](#belugahttpuser-agentrotationstrategy)
* [Examples](#examples)
  * [Timeout and body size](#timeout-and-body-size)
  * [Fixed user agent](#fixed-user-agent)
  * [Rotating user agents](#rotating-user-agents)

# Configuration

### `beluga.http.timeout`
- **Type:** duration, for example `30s`, `500ms` or `PT1M`. A number without a unit is read as milliseconds.
- **Required:** false
- **Default:** 30s
- **Description:** The maximum time a request may take, covering both connecting and reading the complete response.
  A request that takes longer fails, even when the server keeps sending data slowly. A page that fails this way makes
  its task fail.

### `beluga.http.max-body-size`
- **Type:** data size, for example `10MB` or `512KB`. A number without a unit is read as bytes.
- **Required:** false
- **Default:** 10MB
- **Description:** The maximum size of a response body after decompression. A larger response is rejected rather than
  cut off, so a page that is too large makes its task fail. Must be smaller than 2GB.

## User agent
By default every request sends the `User-Agent` header `Beluga/1.0`. You can replace it with one fixed user agent, or let
Beluga rotate through a list of user agents read from a file. Configure either `fixed` or `rotation`, not both; Beluga
refuses to start when both are set.

A user agent is chosen once per request. When a request follows redirects, the same user agent is sent for each of them.

### `beluga.http.user-agent.fixed.value`
- **Type:** string
- **Required:** true, when `beluga.http.user-agent.fixed` is configured
- **Description:** The user agent sent with every request. Must not be blank. Can't be combined with
  `beluga.http.user-agent.rotation`.

### `beluga.http.user-agent.rotation.file`
- **Type:** string, a path to a file
- **Required:** true, when `beluga.http.user-agent.rotation` is configured
- **Description:** The file containing the user agents to rotate through, one per line. Whitespace around each line is
  removed and blank lines are skipped. The file must exist, be readable, be UTF-8 encoded and contain at least one user
  agent, otherwise Beluga refuses to start. The file is read once at startup, so changes to it take effect after a
  restart. In Docker, mount the file into the container and use the path inside the container.

### `beluga.http.user-agent.rotation.strategy`
- **Type:** string
- **Required:** false
- **Default:** ROUND_ROBIN
- **Allowed values:** ROUND_ROBIN, RANDOM
- **Description:** How the next user agent is picked from the file. `ROUND_ROBIN` uses the user agents in the order of
  the file and starts again at the top after the last one. `RANDOM` picks a user agent at random for every request, so
  the same one can be used several times in a row.

# Examples

## Timeout and body size
```yaml
beluga:
  http:
    timeout: 60s
    max-body-size: 20MB
```

## Fixed user agent
```yaml
beluga:
  http:
    user-agent:
      fixed:
        value: "Mozilla/5.0 (compatible; MyCrawler/1.0; +https://example.com/crawler)"
```

## Rotating user agents
```yaml
beluga:
  http:
    user-agent:
      rotation:
        file: /app/config/user-agents.txt
        strategy: RANDOM
```

With `user-agents.txt` containing one user agent per line:
```text
Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36
Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15
Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0
```
