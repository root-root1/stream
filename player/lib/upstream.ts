/**
 * Shared rules for talking to the streaming backend.
 *
 * Everything the browser needs is fetched by this app's own server and passed
 * through, so the backend and the S3 bucket need no CORS configuration. The
 * price of a proxy is that it must never become an open relay, hence the
 * allowlist below.
 */

export const STREAMING_SERVICE_URL =
  process.env.STREAMING_SERVICE_URL ?? "http://localhost:8085";

/** Proxy path the browser uses in place of an upstream URL. */
export function proxyPath(upstreamUrl: string): string {
  return `/api/hls?u=${encodeURIComponent(upstreamUrl)}`;
}

/**
 * Only the streaming service and the S3 endpoints it signs URLs for may be
 * fetched. Without this the `u` parameter would let any caller use this app to
 * reach arbitrary hosts, including addresses only this server can see.
 */
export function isAllowedUpstream(raw: string): boolean {
  let url: URL;
  try {
    url = new URL(raw);
  } catch {
    return false;
  }
  if (url.protocol !== "http:" && url.protocol !== "https:") return false;

  const service = new URL(STREAMING_SERVICE_URL);
  if (url.host === service.host) return true;

  // Presigned segment URLs, e.g. <bucket>.s3.<region>.amazonaws.com
  return url.hostname.endsWith(".amazonaws.com");
}

export function isPlaylist(url: string, contentType: string | null): boolean {
  if (contentType && /mpegurl/i.test(contentType)) return true;
  try {
    return new URL(url).pathname.toLowerCase().endsWith(".m3u8");
  } catch {
    return false;
  }
}

/**
 * Rewrites a playlist so every reference inside it also comes back through this
 * proxy. Lines are resolved against the playlist's own URL first, so this works
 * whether the backend emits absolute URLs or plain relative names.
 */
export function rewritePlaylist(body: string, playlistUrl: string): string {
  return body
    .split("\n")
    .map((line) => {
      const trimmed = line.trim();
      // TODO: #EXT-X-KEY and #EXT-X-MEDIA carry URI="..." attributes that will
      // also need rewriting if encoding starts emitting encrypted or
      // alternate-audio renditions.
      if (!trimmed || trimmed.startsWith("#")) return line;
      try {
        return proxyPath(new URL(trimmed, playlistUrl).toString());
      } catch {
        return line;
      }
    })
    .join("\n");
}
