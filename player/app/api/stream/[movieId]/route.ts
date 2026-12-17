import { NextRequest, NextResponse } from "next/server";
import { STREAMING_SERVICE_URL, proxyPath } from "@/lib/upstream";
import type { PlaybackInfo, StreamingResponse } from "@/lib/types";

export const dynamic = "force-dynamic";

const UUID_RE =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * Resolves a movie id to something the browser can play.
 *
 * Calls streaming-services for the movie's playlist URL, then hands back a
 * same-origin proxy URL instead, so the player never makes a cross-origin
 * request.
 */
export async function GET(
  _request: NextRequest,
  { params }: { params: Promise<{ movieId: string }> },
) {
  const { movieId } = await params;

  if (!UUID_RE.test(movieId)) {
    return NextResponse.json(
      { error: "That does not look like a movie id (expected a UUID)." },
      { status: 400 },
    );
  }

  let upstream: Response;
  try {
    upstream = await fetch(
      `${STREAMING_SERVICE_URL}/api/v1/stream/${movieId}`,
      { cache: "no-store", headers: { Accept: "application/json" } },
    );
  } catch {
    return NextResponse.json(
      {
        error: `Could not reach the streaming service at ${STREAMING_SERVICE_URL}. Is it running?`,
      },
      { status: 502 },
    );
  }

  if (upstream.status === 404) {
    return NextResponse.json(
      {
        error:
          "No stream for that movie. It may not be encoded yet - the video.encoded consumer writes the playlist key once encoding finishes.",
      },
      { status: 404 },
    );
  }

  if (!upstream.ok) {
    return NextResponse.json(
      { error: `Streaming service returned ${upstream.status}.` },
      { status: 502 },
    );
  }

  const data = (await upstream.json()) as StreamingResponse;
  const playback: PlaybackInfo = {
    movieId: data.movieId,
    playlistUrl: proxyPath(data.streamingUrl),
    quality: data.quality,
    expireInMinutes: data.expireInMinutes,
  };

  return NextResponse.json(playback, {
    headers: { "Cache-Control": "no-store" },
  });
}
