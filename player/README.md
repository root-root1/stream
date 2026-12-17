# Streams player

A small Next.js player for the `streaming-services` API. Enter a movie id, it
plays that movie's HLS stream.

## Running

```bash
cp .env.local.example .env.local   # adjust if the service is not on :8085
npm install
npm run dev                        # http://localhost:3000
```

Needs, on the backend side:

- `streaming-services` running (default `http://localhost:8085`)
- the SSH tunnel up, since the service reads Redis
- a movie that finished encoding, so `streaming:playlist:{movieId}` exists in
  Redis and `encoded/{movieId}/...` exists in S3

## How it works

Playback goes through this app rather than straight to the backend:

```
browser -> /api/stream/{movieId}  -> streaming-services  (gets the playlist URL)
browser -> /api/hls?u=<playlist>  -> streaming-services  (master, rewritten)
browser -> /api/hls?u=<playlist>  -> streaming-services  (variant, rewritten)
browser -> /api/hls?u=<segment>   -> S3 presigned URL    (streamed through)
```

Every request the browser makes is same-origin, so neither the streaming
service nor the S3 bucket needs CORS headers. `app/api/hls/route.ts` rewrites
each playlist so its children come back through the proxy too, resolving
relative lines against the playlist's own URL.

`lib/upstream.ts` holds an allowlist (the streaming service's host, plus
`*.amazonaws.com`) so the `u` parameter cannot be used to reach other hosts.

## Extending it

- **Catalogue**: add a route that calls content-service `GET /api/v1/movies`
  and list them instead of typing ids. `lib/types.ts` is where the shared
  response shapes live.
- **Auth**: the streaming API has no authentication yet. When it gets some,
  attach the credential in `app/api/stream/[movieId]/route.ts` and
  `app/api/hls/route.ts` - both are server-side, so tokens stay off the client.
- **Encrypted or multi-audio streams**: `rewritePlaylist` skips `#` lines, so
  `EXT-X-KEY` / `EXT-X-MEDIA` `URI="..."` attributes need handling once the
  encoder emits them (marked with a TODO).
- **Direct playback**: with CORS configured on the service and bucket, the
  browser could load `streamingUrl` directly and `/api/hls` could be dropped.
  Behind CloudFront with signed cookies the proxy also becomes unnecessary.
