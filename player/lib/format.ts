/** Formats seconds as m:ss, or h:mm:ss once past an hour. */
export function formatTime(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds < 0) return "0:00";
  const total = Math.floor(seconds);
  const s = total % 60;
  const m = Math.floor(total / 60) % 60;
  const h = Math.floor(total / 3600);
  const ss = String(s).padStart(2, "0");
  return h > 0 ? `${h}:${String(m).padStart(2, "0")}:${ss}` : `${m}:${ss}`;
}

export function formatBitrate(bitsPerSecond: number): string {
  if (!Number.isFinite(bitsPerSecond) || bitsPerSecond <= 0) return "-";
  const mbps = bitsPerSecond / 1_000_000;
  return mbps >= 1
    ? `${mbps.toFixed(1)} Mbps`
    : `${Math.round(bitsPerSecond / 1000)} kbps`;
}
