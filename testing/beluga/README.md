# Beluga against the test server

Builds Beluga from this repository and runs it in Docker next to the [test server](../test-server), so a change can be
tried end to end without installing anything but Docker.

The files you run with are git-ignored, so you can change them for your own testing. Create them once from the
examples:

```
cp docker-compose.example.yml docker-compose.yml
cp ../test-server/docker-compose.example.yml ../test-server/docker-compose.yml
cp application.example.yml application.yml
for i in $(seq 1 500); do echo "http://test-server:8090/product/$i"; done > urls.txt
```

Then start Beluga and the test server:

```
docker compose up --build
```

`application.yml` and `urls.txt` have to exist before the first start: Docker creates an empty directory in place of
a missing file.

- Beluga listens on port 8080 and the test server on 8090. Set `BELUGA_PORT` or `TEST_SERVER_PORT` to use other
  ports, for example `BELUGA_PORT=18080 docker compose up --build`.
- `application.yml` is Beluga's configuration (mounted as `BELUGA_CONFIGURATION_FILE`). It defines one job,
  `test-server-products`, that scrapes the 500 product pages listed in `urls.txt` at 10 tasks per second.
- Inside the compose network the test server is reachable as `http://test-server:8090`. Edit the `command` in
  `../test-server/docker-compose.yml` to make it slower, rate limited or failing.
- The database and the results are kept in Docker volumes. `docker compose down -v` removes them, so the next start
  begins with a fresh database.

Run the job and look at the results:

```
curl -X POST http://localhost:8080/jobs/1/executions
curl http://localhost:8080/jobs/1/executions/1
curl "http://localhost:8080/jobs/1/executions/1/tasks?page=0&size=10"
```

Check that no URL was requested twice:

```
curl http://localhost:8090/__stats
```
