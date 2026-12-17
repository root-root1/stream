# streams

A video streaming platform built as four Spring Boot services plus a Next.js
player. Upload a video against a movie, it is transcoded to multi-bitrate HLS
in the background, and the player streams it through time-limited signed URLs.

## Services

| Service | Port | Responsibility |
|---|---|---|
| `content-service` | 8081 | Movie catalogue in Postgres; consumes both Kafka topics to track video state |
| `video-service` | 8082 | Accepts uploads, stores the master in S3, publishes `video.uploaded` |
| `streaming-services` | 8085 | Serves HLS playlists, signs segment URLs, reads playlist keys from Redis |
| `encoding-service` | 8087 | Transcodes with ffmpeg to 4 renditions, uploads HLS, publishes `video.encoded` |
| `player` | 3000 | Next.js player: enter a movie id and watch |

Java 25, Spring Boot 4.2.0, Maven wrapper per service.

## How a video flows through the system

```
POST /api/v1/movies                     content-service   row created, video_status=PENDING
POST /api/v1/videos/upload/{movieId}    video-service     stored at raw/{movieId}/{uuid}_{file}
      |
      +-- kafka: video.uploaded ------>  content-service   video_key saved, status=UPLOADED
      |                                  encoding-service  downloads, ffmpeg -> 1080/720/480/360p
      |                                                    uploads encoded/{movieId}/...
      |
      +-- kafka: video.encoded ------->  content-service   hls_url saved, status=READY
                                         streaming-services redis: streaming:playlist:{movieId}
                                                            -> encoded/{movieId}/master.m3u8

GET /api/v1/stream/{movieId}            streaming-services returns a playlist URL
```

### S3 layout

```
raw/{movieId}/{uuid}_{filename}              the uploaded master
encoded/{movieId}/master.m3u8                multi-bitrate manifest
encoded/{movieId}/{1080p,720p,480p,360p}/playlist.m3u8
encoded/{movieId}/{1080p,720p,480p,360p}/segment_NNN.ts
```

The bucket is private (all public-access blocks on, no bucket policy). Nothing
is readable without a presigned URL.

## Prerequisites

Postgres, Redis, Kafka and ffmpeg. Postgres, Redis and Kafka run on an EC2 host
and are reached over an SSH tunnel:

```bash
cp scripts/.env.example scripts/.env     # TUNNEL_HOST, TUNNEL_USER, TUNNEL_KEY
./scripts/tunnel.sh up                   # postgres 5432, redis 6379, kafka 9092, es 9200
./scripts/tunnel.sh status
./scripts/tunnel.sh down
```

`content_db` must exist in Postgres; schema is created by
`spring.jpa.hibernate.ddl-auto=update`.

## Configuration

No credentials live in the repository. Each service reads a git-ignored `.env`
beside it, loaded by `spring-dotenv`; copy the template and fill it in:

```bash
for d in content-service video-service encoding-service streaming-services; do
  cp $d/.env.example $d/.env
done
```

| Service | Variables |
|---|---|
| `content-service` | `POSTGRES_URL`, `POSTGRES_USERNAME`, `POSTGRES_PASSWORD` |
| `video-service` | `AWS_ACCESS_KEY`, `AWS_SECRET_KEY`, `AWS_REGION`, `AWS_BUCKET_NAME` |
| `encoding-service` | the AWS four, plus optional `FFMPEG_PATH`, `TEMP_DIR` |
| `streaming-services` | the AWS four, plus `REDIS_PASSWORD` |

> `spring-dotenv` reads `.env` from the **process working directory**. In
> IntelliJ set each run configuration's working directory to its module folder,
> or the variables resolve to nothing and startup fails with
> `'url' must start with "jdbc"`. `content-service` is immune: its
> `application.properties` imports the file explicitly via
> `spring.config.import`.
>
> The dependency is declared `<optional>true</optional>`, so it is **not**
> packaged into `mvn package` output. A built jar needs the variables supplied
> by the environment.

## Running

Each service, from its own directory:

```bash
cd content-service && ./mvnw spring-boot:run
```

The player:

```bash
cd player
cp .env.local.example .env.local      # STREAMING_SERVICE_URL, default :8085
npm install
npm run dev                           # http://localhost:3000
```

Open `http://localhost:3000/?movieId=<uuid>` to play a movie directly.

## API

### content-service (8081)

| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/v1/movies` | `title` and `genre` required |
| `GET` | `/api/v1/movies` | all movies |
| `GET` | `/api/v1/movies/{movieId}` | one movie |
| `GET` | `/api/v1/movies/genre/{genre}` | `ACTION COMEDY FANTASY DRAMA HORROR THRILLER ROMANCE DOCUMENTARY ANIMATION SCI_FI` |
| `GET` | `/api/v1/movies/search?title=` | case-insensitive title contains |

```bash
curl -X POST localhost:8081/api/v1/movies \
  -H 'Content-Type: application/json' \
  -d '{"title":"Example","genre":"ACTION","releaseYear":2026,"durationMinutes":120}'
```

`video_status` moves `PENDING → UPLOADED → READY`, or `FAILED` when encoding
reports failure. The `VideoStatus` enum also declares `ENCODING` and `ENCODED`,
but nothing assigns them - encoding-service publishes no progress event.

### video-service (8082)

```bash
curl -F "file=@movie.mp4" localhost:8082/api/v1/videos/upload/{movieId}
```

Accepts up to 2 GB.

### streaming-services (8085)

| Method | Path | Notes |
|---|---|---|
| `GET` | `/api/v1/stream/{movieId}` | playlist URL for the player; 404 if not encoded |
| `GET` | `/api/v1/stream/{movieId}/playlist?path=` | playlist with its references signed |

`path` must be an `.m3u8` object under `encoded/{movieId}/`; anything else is
rejected with 400. Nested playlists are rewritten back to this endpoint and
only leaf segments are presigned, because a player resolves playlist references
relative to where it fetched them and a direct S3 URL would leave them unsigned.

## Player

Proxies every request through its own server (`/api/stream`, `/api/hls`), so
neither the service nor the bucket needs CORS configuration. Features: quality
selection per rendition or automatic, speed, scrubbing with buffer indicator,
volume, fullscreen, picture-in-picture, a stats overlay, keyboard shortcuts and
remembered preferences. See `player/README.md`.

## Error handling

Each consuming service configures a `DefaultErrorHandler`: failed records are
retried with an exponential back-off (1s, 2s, 4s, 8s, capped at 15s total) and
then republished to `<topic>.DLT` rather than discarded. Records that failed to
deserialize are forwarded as raw bytes, since the payload is usually the only
clue to the cause.

Dead-letter topics in use: `video.uploaded.DLT`, `video.encoded.DLT`.

## Known issues

- **No authentication.** Any caller who knows a movie id can obtain a playing
  stream, and `GET /api/v1/movies` publishes the ids. Signing keeps the bucket
  private; it does not decide who may watch.
- **`hls_url` is not directly playable.** It addresses the master playlist in a
  private bucket, so it identifies the object but cannot be opened as-is;
  playback goes through streaming-services, which signs each request.
- Behind a TLS-terminating proxy, set `server.forward-headers-strategy` so
  rewritten playlist links stay `https`.
