# API
By default the REST API is open: anyone who can reach Beluga's port can manage jobs, control executions and read results.
That is fine on localhost, but when Beluga runs on a server or a shared network you should protect the API with a key.

# Contents
* [Configuration](#configuration)
  * [Security](#security)
    * [beluga.api.security.key](#belugaapisecuritykey)
* [Examples](#examples)
  * [API key from an environment variable](#api-key-from-an-environment-variable)
  * [Calling the API with the key](#calling-the-api-with-the-key)

# Configuration

## Security

### `beluga.api.security.key`
- **Type:** string
- **Required:** false
- **Constraints:** Must not be empty or blank, otherwise Beluga refuses to start. An environment variable set to an empty
  value counts as blank. To run without a key, leave the property out.
- **Description:** The key clients must send to use the API. When set, every request must send the header
  `Authorization: Bearer <key>`; a request without it, or with a different key, gets a `401 Unauthorized` with an empty
  body. The health endpoints under `/actuator/health` don't require the key. When not set, the API is open and Beluga
  logs a warning at startup. Reference an environment variable instead of putting the key in plain text.

# Examples

## API key from an environment variable
```yaml
beluga:
  api:
    security:
      key: ${BELUGA_API_KEY}
```

## Calling the API with the key
```shell
curl -H "Authorization: Bearer $BELUGA_API_KEY" "http://localhost:8080/jobs?page=0&size=50"
```
