"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Hls, { type Level } from "hls.js";
import Controls, { type Rendition } from "@/components/Controls";
import { formatBitrate } from "@/lib/format";
import { DEFAULT_PREFS, loadPrefs, savePrefs, type Prefs } from "@/lib/prefs";

interface Props {
  /** Same-origin playlist URL from /api/stream/{movieId}. */
  src: string;
  onError: (message: string) => void;
}

interface Stats {
  droppedFrames: number;
  bufferAhead: number;
  bitrate: number;
  resolution: string;
}

export default function VideoPlayer({ src, onError }: Props) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const shellRef = useRef<HTMLDivElement>(null);
  const hlsRef = useRef<Hls | null>(null);
  const hideTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const [prefs, setPrefs] = useState<Prefs>(DEFAULT_PREFS);
  const [renditions, setRenditions] = useState<Rendition[]>([]);
  const [selectedLevel, setSelectedLevel] = useState(-1);
  const [activeHeight, setActiveHeight] = useState<number | null>(null);
  const [canSelectQuality, setCanSelectQuality] = useState(false);
  const [playing, setPlaying] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [buffered, setBuffered] = useState(0);
  const [waiting, setWaiting] = useState(true);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isPip, setIsPip] = useState(false);
  const [canPip, setCanPip] = useState(false);
  const [statsVisible, setStatsVisible] = useState(false);
  const [stats, setStats] = useState<Stats>({
    droppedFrames: 0,
    bufferAhead: 0,
    bitrate: 0,
    resolution: "-",
  });
  const [controlsVisible, setControlsVisible] = useState(true);

  // Preferences are read on the client only, after hydration.
  useEffect(() => {
    setPrefs(loadPrefs());
    setCanPip(
      typeof document !== "undefined" && document.pictureInPictureEnabled,
    );
  }, []);

  const persist = useCallback((next: Prefs) => {
    setPrefs(next);
    savePrefs(next);
  }, []);

  /** Picks the level matching a remembered height, or -1 for automatic. */
  const levelForHeight = useCallback((levels: Level[], height: number) => {
    if (height <= 0) return -1;
    const i = levels.findIndex((l) => l.height === height);
    return i;
  }, []);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    video.volume = prefs.volume;
    video.muted = prefs.muted;
    video.playbackRate = prefs.playbackRate;

    if (Hls.isSupported()) {
      const hls = new Hls({ enableWorker: true });
      hlsRef.current = hls;
      hls.loadSource(src);
      hls.attachMedia(video);

      hls.on(Hls.Events.MANIFEST_PARSED, (_e, data) => {
        const list: Rendition[] = data.levels
          .map((l, index) => ({
            index,
            height: l.height,
            bitrate: l.bitrate,
          }))
          .sort((a, b) => b.height - a.height);
        setRenditions(list);
        setCanSelectQuality(list.length > 1);

        const remembered = levelForHeight(data.levels, prefs.qualityHeight);
        hls.currentLevel = remembered;
        setSelectedLevel(remembered);

        void video.play().catch(() => {
          /* autoplay blocked - the user can press play */
        });
      });

      hls.on(Hls.Events.LEVEL_SWITCHED, (_e, data) => {
        const level = hls.levels[data.level];
        if (!level) return;
        setActiveHeight(level.height);
        setStats((s) => ({
          ...s,
          bitrate: level.bitrate,
          resolution: `${level.width}x${level.height}`,
        }));
      });

      hls.on(Hls.Events.ERROR, (_e, data) => {
        if (!data.fatal) return;
        switch (data.type) {
          case Hls.ErrorTypes.NETWORK_ERROR:
            onError(
              "Network error loading the stream. A presigned URL may have expired - try again.",
            );
            break;
          case Hls.ErrorTypes.MEDIA_ERROR:
            hls.recoverMediaError();
            break;
          default:
            onError(`Playback failed: ${data.details}`);
        }
      });

      return () => {
        hls.destroy();
        hlsRef.current = null;
      };
    }

    // Safari plays HLS natively, but exposes no rendition control.
    if (video.canPlayType("application/vnd.apple.mpegurl")) {
      video.src = src;
      setCanSelectQuality(false);
      return;
    }

    onError("This browser cannot play HLS.");
    // prefs are applied imperatively above; re-running on every change would
    // tear down the stream, so only src is a dependency here.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [src, onError, levelForHeight]);

  // Media element events -> React state.
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    const onTime = () => {
      setCurrentTime(video.currentTime);
      if (video.buffered.length > 0) {
        const end = video.buffered.end(video.buffered.length - 1);
        setBuffered(end);
        setStats((s) => ({
          ...s,
          bufferAhead: Math.max(0, end - video.currentTime),
          droppedFrames: video.getVideoPlaybackQuality?.().droppedVideoFrames ?? 0,
        }));
      }
    };
    const onMeta = () => setDuration(video.duration);
    const onPlay = () => setPlaying(true);
    const onPause = () => setPlaying(false);
    const onWaiting = () => setWaiting(true);
    const onPlaying = () => setWaiting(false);
    const onEnterPip = () => setIsPip(true);
    const onLeavePip = () => setIsPip(false);

    video.addEventListener("timeupdate", onTime);
    video.addEventListener("progress", onTime);
    video.addEventListener("loadedmetadata", onMeta);
    video.addEventListener("durationchange", onMeta);
    video.addEventListener("play", onPlay);
    video.addEventListener("pause", onPause);
    video.addEventListener("waiting", onWaiting);
    video.addEventListener("playing", onPlaying);
    video.addEventListener("enterpictureinpicture", onEnterPip);
    video.addEventListener("leavepictureinpicture", onLeavePip);

    return () => {
      video.removeEventListener("timeupdate", onTime);
      video.removeEventListener("progress", onTime);
      video.removeEventListener("loadedmetadata", onMeta);
      video.removeEventListener("durationchange", onMeta);
      video.removeEventListener("play", onPlay);
      video.removeEventListener("pause", onPause);
      video.removeEventListener("waiting", onWaiting);
      video.removeEventListener("playing", onPlaying);
      video.removeEventListener("enterpictureinpicture", onEnterPip);
      video.removeEventListener("leavepictureinpicture", onLeavePip);
    };
  }, []);

  useEffect(() => {
    const onFs = () => setIsFullscreen(Boolean(document.fullscreenElement));
    document.addEventListener("fullscreenchange", onFs);
    return () => document.removeEventListener("fullscreenchange", onFs);
  }, []);

  const togglePlay = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    if (video.paused) void video.play().catch(() => undefined);
    else video.pause();
  }, []);

  const seek = useCallback((seconds: number) => {
    const video = videoRef.current;
    if (!video) return;
    video.currentTime = seconds;
    setCurrentTime(seconds);
  }, []);

  const skip = useCallback(
    (delta: number) => {
      const video = videoRef.current;
      if (!video) return;
      seek(
        Math.min(Math.max(0, video.currentTime + delta), video.duration || 0),
      );
    },
    [seek],
  );

  const setVolume = useCallback(
    (value: number) => {
      const video = videoRef.current;
      if (!video) return;
      video.volume = value;
      video.muted = value === 0;
      persist({ ...prefs, volume: value, muted: value === 0 });
    },
    [persist, prefs],
  );

  const toggleMute = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    const muted = !video.muted;
    video.muted = muted;
    persist({ ...prefs, muted });
  }, [persist, prefs]);

  const selectLevel = useCallback(
    (index: number) => {
      const hls = hlsRef.current;
      if (!hls) return;
      hls.currentLevel = index;
      setSelectedLevel(index);
      persist({
        ...prefs,
        qualityHeight: index === -1 ? 0 : (hls.levels[index]?.height ?? 0),
      });
    },
    [persist, prefs],
  );

  const setRate = useCallback(
    (rate: number) => {
      const video = videoRef.current;
      if (!video) return;
      video.playbackRate = rate;
      persist({ ...prefs, playbackRate: rate });
    },
    [persist, prefs],
  );

  const toggleFullscreen = useCallback(() => {
    if (document.fullscreenElement) void document.exitFullscreen();
    else void shellRef.current?.requestFullscreen().catch(() => undefined);
  }, []);

  const togglePip = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    if (document.pictureInPictureElement) void document.exitPictureInPicture();
    else void video.requestPictureInPicture().catch(() => undefined);
  }, []);

  // Keyboard shortcuts, scoped to the player so the page stays usable.
  const onKeyDown = useCallback(
    (e: React.KeyboardEvent) => {
      const tag = (e.target as HTMLElement).tagName;
      if (tag === "INPUT" && (e.key === "ArrowLeft" || e.key === "ArrowRight")) {
        return; // let range inputs handle their own arrows
      }
      switch (e.key) {
        case " ":
        case "k":
          e.preventDefault();
          togglePlay();
          break;
        case "ArrowLeft":
          e.preventDefault();
          skip(-10);
          break;
        case "ArrowRight":
          e.preventDefault();
          skip(10);
          break;
        case "ArrowUp":
          e.preventDefault();
          setVolume(Math.min(1, prefs.volume + 0.1));
          break;
        case "ArrowDown":
          e.preventDefault();
          setVolume(Math.max(0, prefs.volume - 0.1));
          break;
        case "m":
          toggleMute();
          break;
        case "f":
          toggleFullscreen();
          break;
        case "p":
          togglePip();
          break;
        default:
          if (/^[0-9]$/.test(e.key) && duration > 0) {
            seek((duration * Number(e.key)) / 10);
          }
      }
    },
    [
      duration,
      prefs.volume,
      seek,
      skip,
      toggleFullscreen,
      toggleMute,
      togglePip,
      togglePlay,
      setVolume,
    ],
  );

  // Fade the controls out while playing and the pointer is still.
  const wake = useCallback(() => {
    setControlsVisible(true);
    if (hideTimer.current) clearTimeout(hideTimer.current);
    hideTimer.current = setTimeout(() => {
      if (!videoRef.current?.paused) setControlsVisible(false);
    }, 2600);
  }, []);

  useEffect(() => () => {
    if (hideTimer.current) clearTimeout(hideTimer.current);
  }, []);

  return (
    <div
      className={`shell${controlsVisible || !playing ? "" : " idle"}`}
      ref={shellRef}
      tabIndex={0}
      onKeyDown={onKeyDown}
      onMouseMove={wake}
      onMouseLeave={() => playing && setControlsVisible(false)}
    >
      <video
        ref={videoRef}
        playsInline
        onClick={togglePlay}
        onDoubleClick={toggleFullscreen}
      />

      {waiting && <div className="spinner" aria-label="Buffering" />}

      {statsVisible && (
        <dl className="stats">
          <div>
            <dt>Resolution</dt>
            <dd>{stats.resolution}</dd>
          </div>
          <div>
            <dt>Bitrate</dt>
            <dd>{formatBitrate(stats.bitrate)}</dd>
          </div>
          <div>
            <dt>Buffer ahead</dt>
            <dd>{stats.bufferAhead.toFixed(1)}s</dd>
          </div>
          <div>
            <dt>Dropped frames</dt>
            <dd>{stats.droppedFrames}</dd>
          </div>
        </dl>
      )}

      <Controls
        playing={playing}
        muted={prefs.muted}
        volume={prefs.volume}
        currentTime={currentTime}
        duration={duration}
        buffered={buffered}
        playbackRate={prefs.playbackRate}
        renditions={renditions}
        selectedLevel={selectedLevel}
        activeHeight={activeHeight}
        canSelectQuality={canSelectQuality}
        isFullscreen={isFullscreen}
        canPip={canPip}
        isPip={isPip}
        statsVisible={statsVisible}
        onTogglePlay={togglePlay}
        onSeek={seek}
        onSkip={skip}
        onVolume={setVolume}
        onToggleMute={toggleMute}
        onSelectLevel={selectLevel}
        onRate={setRate}
        onToggleFullscreen={toggleFullscreen}
        onTogglePip={togglePip}
        onToggleStats={() => setStatsVisible((v) => !v)}
      />
    </div>
  );
}
