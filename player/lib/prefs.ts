/**
 * Per-viewer playback preferences.
 *
 * Browser storage can throw (private windows, blocked site data) and is scoped
 * to one browser, so every access is guarded and the player must work when it
 * returns nothing. Only conveniences live here, never anything that matters.
 */

const KEY = "streams-player-prefs";

export interface Prefs {
  volume: number;
  muted: boolean;
  /** Rendition height to prefer, or 0 for automatic. */
  qualityHeight: number;
  playbackRate: number;
}

export const DEFAULT_PREFS: Prefs = {
  volume: 1,
  muted: false,
  qualityHeight: 0,
  playbackRate: 1,
};

export function loadPrefs(): Prefs {
  try {
    const raw = window.localStorage.getItem(KEY);
    if (!raw) return DEFAULT_PREFS;
    const parsed = JSON.parse(raw) as Partial<Prefs>;
    return {
      volume:
        typeof parsed.volume === "number" &&
        parsed.volume >= 0 &&
        parsed.volume <= 1
          ? parsed.volume
          : DEFAULT_PREFS.volume,
      muted:
        typeof parsed.muted === "boolean" ? parsed.muted : DEFAULT_PREFS.muted,
      qualityHeight:
        typeof parsed.qualityHeight === "number" ? parsed.qualityHeight : 0,
      playbackRate:
        typeof parsed.playbackRate === "number" &&
        parsed.playbackRate > 0 &&
        parsed.playbackRate <= 4
          ? parsed.playbackRate
          : DEFAULT_PREFS.playbackRate,
    };
  } catch {
    return DEFAULT_PREFS;
  }
}

export function savePrefs(prefs: Prefs): void {
  try {
    window.localStorage.setItem(KEY, JSON.stringify(prefs));
  } catch {
    /* storage unavailable - preferences simply do not persist */
  }
}
