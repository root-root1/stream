"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import VideoPlayer from "@/components/VideoPlayer";
import type { PlaybackInfo } from "@/lib/types";

export default function Home() {
  const [movieId, setMovieId] = useState("");
  const [playback, setPlayback] = useState<PlaybackInfo | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const handleError = useCallback((message: string) => setError(message), []);

  const load = useCallback(async (id: string) => {
    setError(null);
    setPlayback(null);
    setLoading(true);
    try {
      const res = await fetch(`/api/stream/${id}`, { cache: "no-store" });
      const body = await res.json();
      if (!res.ok) {
        setError(body.error ?? `Request failed (${res.status}).`);
        return;
      }
      setPlayback(body as PlaybackInfo);
    } catch {
      setError("Could not reach the player API.");
    } finally {
      setLoading(false);
    }
  }, []);

  // ?movieId=... plays straight away, so a link can be shared or bookmarked.
  const autoLoaded = useRef(false);
  useEffect(() => {
    if (autoLoaded.current) return;
    const fromUrl = new URLSearchParams(window.location.search).get("movieId");
    if (!fromUrl) return;
    autoLoaded.current = true;
    setMovieId(fromUrl);
    void load(fromUrl);
  }, [load]);

  async function play(e: React.FormEvent) {
    e.preventDefault();
    const id = movieId.trim();
    // Keep the address bar in step so the current movie stays linkable.
    window.history.replaceState(null, "", `?movieId=${encodeURIComponent(id)}`);
    await load(id);
  }

  return (
    <main>
      <header>
        <h1>Streams player</h1>
        <p className="sub">Enter a movie id to play its encoded stream.</p>
      </header>

      <form onSubmit={play}>
        <input
          value={movieId}
          onChange={(e) => setMovieId(e.target.value)}
          placeholder="00000000-0000-0000-0000-000000000000"
          aria-label="Movie id"
          spellCheck={false}
        />
        <button type="submit" disabled={loading || movieId.trim().length === 0}>
          {loading ? "Loading…" : "Play"}
        </button>
      </form>

      {error && <p className="error">{error}</p>}

      {playback && (
        <section>
          <VideoPlayer src={playback.playlistUrl} onError={handleError} />
          <p className="shortcuts">
            <kbd>space</kbd> play · <kbd>←</kbd>/<kbd>→</kbd> 10s ·{" "}
            <kbd>↑</kbd>/<kbd>↓</kbd> volume · <kbd>m</kbd> mute ·{" "}
            <kbd>f</kbd> fullscreen · <kbd>p</kbd> picture-in-picture ·{" "}
            <kbd>0</kbd>–<kbd>9</kbd> seek
          </p>
          <dl className="meta">
            <div>
              <dt>Movie</dt>
              <dd>{playback.movieId}</dd>
            </div>
            <div>
              <dt>Quality</dt>
              <dd>{playback.quality}</dd>
            </div>
            <div>
              <dt>Links expire in</dt>
              <dd>{playback.expireInMinutes} min</dd>
            </div>
          </dl>
        </section>
      )}
    </main>
  );
}
