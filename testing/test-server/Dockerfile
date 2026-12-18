FROM python:3.12-slim

WORKDIR /app
COPY server.py generate_files.py ./
RUN python generate_files.py

EXPOSE 8090
ENTRYPOINT ["python", "-u", "server.py"]
CMD ["--directory", "files"]
