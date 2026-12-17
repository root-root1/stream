"use client";

import { useEffect, useRef, useState } from "react";
import { formatTime } from "@/lib/format";

export interface Rendition {
  /** hls.js level index, or -1 for automatic. */
  index: number;
  height: number;
  bitrate: number;
}

interface Props {
  playing: boolean;
  muted: boolean;
  volume: number;
  currentTime: number;
  duration: number;
  buffered: number;
  playbackRate: number;
  renditions: Rendition[];
  /** Selected rendition index, -1 when automatic. */
  selectedLevel: number;
  /** Rendition actually playing, used to annotate "Auto". */
  activeHeight: number | null;
  canSelectQuality: boolean;
  isFullscreen: boolean;
  canPip: boolean;
  isPip: boolean;
  statsVisible: boolean;
  onTogglePlay: () => void;
  onSeek: (seconds: number) => void;
  onSkip: (delta: number) => void;
  onVolume: (value: number) => void;
  onToggleMute: () => void;
  onSelectLevel: (index: number) => void;
  onRate: (rate: number) => void;
  onToggleFullscreen: () => void;
  onTogglePip: () => void;
  onToggleStats: () => void;
}

const RATES = [0.5, 0.75, 1, 1.25, 1.5, 2];

export default function Controls(props: Props) {
  const [menu, setMenu] = useState<"none" | "quality" | "settings">("none");
  const menuRef = useRef<HTMLDivElement>(null);

  // Clicking anywhere else closes an open menu.
  useEffect(() => {
    if (menu === "none") return;
    function onDown(e: MouseEvent) {
      if (!menuRef.current?.contains(e.target as Node)) setMenu("none");
    }
    document.addEventListener("mousedown", onDown);
    return () => document.removeEventListener("mousedown", onDown);
  }, [menu]);

  const progress = props.duration > 0 ? props.currentTime / props.duration : 0;
  const bufferedPct =
    props.duration > 0 ? (props.buffered / props.duration) * 100 : 0;

  const qualityLabel =
    props.selectedLevel === -1
      ? props.activeHeight
        ? `Auto ${props.activeHeight}p`
        : "Auto"
      : `${props.renditions.find((r) => r.index === props.selectedLevel)?.height ?? ""}p`;

  return (
    <div className="controls" ref={menuRef}>
      <div className="scrubber">
        <div className="track">
          <div className="buffered" style={{ width: `${bufferedPct}%` }} />
          <div className="played" style={{ width: `${progress * 100}%` }} />
        </div>
        <input
          type="range"
          min={0}
          max={props.duration || 0}
          step={0.1}
          value={props.currentTime}
          onChange={(e) => props.onSeek(Number(e.target.value))}
          aria-label="Seek"
        />
      </div>

      <div className="row">
        <button
          onClick={props.onTogglePlay}
          aria-label={props.playing ? "Pause" : "Play"}
          title={props.playing ? "Pause (space)" : "Play (space)"}
        >
          {props.playing ? "❚❚" : "▶"}
        </button>

        <button onClick={() => props.onSkip(-10)} title="Back 10s (←)" aria-label="Back 10 seconds">
          ↺10
        </button>
        <button onClick={() => props.onSkip(10)} title="Forward 10s (→)" aria-label="Forward 10 seconds">
          10↻
        </button>

        <div className="volume">
          <button
            onClick={props.onToggleMute}
            aria-label={props.muted ? "Unmute" : "Mute"}
            title="Mute (m)"
          >
            {props.muted || props.volume === 0 ? "🔇" : props.volume < 0.5 ? "🔈" : "🔊"}
          </button>
          <input
            type="range"
            min={0}
            max={1}
            step={0.05}
            value={props.muted ? 0 : props.volume}
            onChange={(e) => props.onVolume(Number(e.target.value))}
            aria-label="Volume"
          />
        </div>

        <span className="time">
          {formatTime(props.currentTime)} / {formatTime(props.duration)}
        </span>

        <span className="spacer" />

        {props.canSelectQuality && (
          <div className="menu-host">
            <button
              onClick={() => setMenu(menu === "quality" ? "none" : "quality")}
              aria-haspopup="true"
              aria-expanded={menu === "quality"}
              title="Quality"
            >
              {qualityLabel}
            </button>
            {menu === "quality" && (
              <ul className="menu" role="menu">
                <li>
                  <button
                    role="menuitemradio"
                    aria-checked={props.selectedLevel === -1}
                    className={props.selectedLevel === -1 ? "on" : ""}
                    onClick={() => {
                      props.onSelectLevel(-1);
                      setMenu("none");
                    }}
                  >
                    Auto
                    {props.activeHeight ? ` (${props.activeHeight}p)` : ""}
                  </button>
                </li>
                {props.renditions.map((r) => (
                  <li key={r.index}>
                    <button
                      role="menuitemradio"
                      aria-checked={props.selectedLevel === r.index}
                      className={props.selectedLevel === r.index ? "on" : ""}
                      onClick={() => {
                        props.onSelectLevel(r.index);
                        setMenu("none");
                      }}
                    >
                      {r.height}p
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}

        <div className="menu-host">
          <button
            onClick={() => setMenu(menu === "settings" ? "none" : "settings")}
            aria-haspopup="true"
            aria-expanded={menu === "settings"}
            title="Settings"
          >
            ⚙
          </button>
          {menu === "settings" && (
            <ul className="menu" role="menu">
              <li className="menu-label">Speed</li>
              {RATES.map((rate) => (
                <li key={rate}>
                  <button
                    role="menuitemradio"
                    aria-checked={props.playbackRate === rate}
                    className={props.playbackRate === rate ? "on" : ""}
                    onClick={() => {
                      props.onRate(rate);
                      setMenu("none");
                    }}
                  >
                    {rate === 1 ? "Normal" : `${rate}x`}
                  </button>
                </li>
              ))}
              <li className="menu-sep" />
              <li>
                <button
                  role="menuitemcheckbox"
                  aria-checked={props.statsVisible}
                  className={props.statsVisible ? "on" : ""}
                  onClick={() => {
                    props.onToggleStats();
                    setMenu("none");
                  }}
                >
                  Stats for nerds
                </button>
              </li>
            </ul>
          )}
        </div>

        {props.canPip && (
          <button
            onClick={props.onTogglePip}
            title="Picture in picture (p)"
            aria-label="Picture in picture"
            className={props.isPip ? "on" : ""}
          >
            ⧉
          </button>
        )}

        <button
          onClick={props.onToggleFullscreen}
          title="Fullscreen (f)"
          aria-label="Fullscreen"
        >
          {props.isFullscreen ? "⤡" : "⤢"}
        </button>
      </div>
    </div>
  );
}
