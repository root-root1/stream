/** Mirrors StreamingResponse from streaming-services. */
export interface StreamingResponse {
  movieId: string;
  streamingUrl: string;
  quality: string;
  expireInMinutes: number;
}

/** What this app hands the browser: the same thing, but proxied. */
export interface PlaybackInfo {
  movieId: string;
  /** Same-origin URL for the player to load. */
  playlistUrl: string;
  quality: string;
  expireInMinutes: number;
}
