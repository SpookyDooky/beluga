# Silo for testing

Silo, an S3 compatible object store, for testing Beluga's S3 result storage. The data
is kept in memory, so every start, including `docker compose restart`, begins empty. The `beluga-results` bucket is
created on every start.

```
cp docker-compose.example.yml docker-compose.yml
docker compose up
```

`docker-compose.yml` is git-ignored, so you can change it for your own testing. The S3 API listens on port 9000 and
the console on 9001 (log in with `user` / `password`). `SILO_PORT` and `SILO_CONSOLE_PORT` change them.

Beluga's configuration:

```yaml
beluga:
  result-storage:
    type: S3
    s3:
      host: http://localhost:9000
      access-key: user
      secret-key: password
      region: us-east-1
      bucket: beluga-results
```

When Beluga runs in Docker, use `host.docker.internal` instead of `localhost`.
