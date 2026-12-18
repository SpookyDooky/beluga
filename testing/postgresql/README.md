# PostgreSQL for testing

A PostgreSQL 17 database for running Beluga against. The data is kept in memory, so every start, including
`docker compose restart`, begins with an empty database.

```
cp docker-compose.example.yml docker-compose.yml
docker compose up
```

`docker-compose.yml` is git-ignored, so you can change it for your own testing. It listens on port 5432
(`POSTGRES_PORT=5433` to change it).

Beluga's configuration:

```yaml
beluga:
  persistence:
    type: POSTGRESQL
    postgresql:
      url: jdbc:postgresql://localhost:5432/beluga
      username: user
      password: password
```

When Beluga runs in Docker, use `host.docker.internal` instead of `localhost`.
