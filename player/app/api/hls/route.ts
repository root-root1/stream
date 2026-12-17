import { NextRequest, NextResponse } from "next/server";
import { isAllowedUpstream, isPlaylist, rewritePlaylist } from "@/lib/upstream";

export const dynamic = "force-dynamic";

/**
 * Passes playlists and segments through to the browser.
 *
 * Playlists are rewritten so their children come back here too; segments are
 * streamed straight through with their presigned query string intact, which is
 * what S3 checks. Because every hop is same-origin from the browser's point of
 * view, neither the streaming service nor the bucket needs CORS headers.
 */
export async function GET(request: NextRequest) {
  const target = request.nextUrl.searchParams.get("u");

  if (!target) {
    return NextResponse.json({ error: "Missing 'u'." }, { status: 400 });
  }
  if (!isAllowedUpstream(target)) {
    return NextResponse.json(
      { error: "Upstream host is not allowed." },
      { status: 403 },
    );
  }

  let upstream: Response;
  try {
    upstream = await fetch(target, { cache: "no-store" });
  } catch {
    return NextResponse.json(
      { error: "Could not reach upstream." },
      { status: 502 },
    );
  }

  if (!upstream.ok) {
    // 403 here usually means a signature expired; 404 means the object is gone.
    return NextResponse.json(
      { error: `Upstream returned ${upstream.status}.` },
      { status: upstream.status },
    );
  }

  const contentType = upstream.headers.get("content-type");

  if (isPlaylist(target, contentType)) {
    const body = rewritePlaylist(await upstream.text(), target);
    return new NextResponse(body, {
      headers: {
        "Content-Type": "application/vnd.apple.mpegurl",
        "Cache-Control": "no-store",
      },
    });
  }

  return new NextResponse(upstream.body, {
    headers: {
      "Content-Type": contentType ?? "video/mp2t",
      "Cache-Control": "no-store",
    },
  });
}
