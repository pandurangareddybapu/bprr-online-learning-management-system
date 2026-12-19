"use client";

import { useEffect, useRef } from "react";
import type { PlaybackGrant } from "@lms/api-client";

export interface PlayerEvents {
  onProgress?: (positionSeconds: number, watchedDeltaSeconds: number) => void;
  onEnded?: (positionSeconds: number) => void;
}

/**
 * Accessible HLS player built on Shaka Player with native controls (keyboard + screen-reader support from the browser).
 * Falls back to native HLS (Safari/iOS). Captions from the playback grant are added as text tracks.
 */
export function VideoPlayer({ grant, startAt = 0, onProgress, onEnded, title }: { grant: PlaybackGrant; startAt?: number; title: string } & PlayerEvents) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const lastTick = useRef<number>(0);
  const watched = useRef<number>(0);
  const callbacks = useRef({ onProgress, onEnded });
  useEffect(() => { callbacks.current = { onProgress, onEnded }; });

  useEffect(() => {
    const video = videoRef.current!;
    let player: any;
    let disposed = false;
    (async () => {
      const mod: any = await import("shaka-player");
      const shaka = mod.default ?? mod;
      shaka.polyfill.installAll();
      if (shaka.Player.isBrowserSupported()) {
        player = new shaka.Player();
        await player.attach(video);
        player.configure({ streaming: { bufferingGoal: 30, rebufferingGoal: 2 }, abr: { enabled: true } });
        try {
          await player.load(grant.manifestUrl, startAt > 5 ? startAt : undefined);
          for (const c of grant.captions) await player.addTextTrackAsync(c.url, c.language, "subtitles", "text/vtt", undefined, c.label);
          const def = grant.captions.find((c) => c.isDefault);
          if (def) { player.selectTextLanguage(def.language); player.setTextTrackVisibility(true); }
        } catch (e) {
          console.error("Playback failed", e);
        }
      } else if (video.canPlayType("application/vnd.apple.mpegurl")) {
        video.src = grant.manifestUrl;
        if (startAt > 5) video.currentTime = startAt;
      }
      if (disposed) await player?.destroy();
    })();
    return () => { disposed = true; void player?.destroy(); };
  }, [grant.manifestUrl, grant.captions, startAt]);

  useEffect(() => {
    const video = videoRef.current!;
    const onTime = () => {
      const now = video.currentTime;
      const delta = now - lastTick.current;
      if (delta > 0 && delta < 2 && !video.paused) watched.current += delta * (video.playbackRate > 0 ? 1 : 0);
      lastTick.current = now;
      if (watched.current >= 15) {
        callbacks.current.onProgress?.(Math.floor(now), Math.floor(watched.current));
        watched.current = 0;
      }
    };
    const onPause = () => { callbacks.current.onProgress?.(Math.floor(video.currentTime), Math.floor(watched.current)); watched.current = 0; };
    const onEnd = () => callbacks.current.onEnded?.(Math.floor(video.duration || video.currentTime));
    video.addEventListener("timeupdate", onTime);
    video.addEventListener("pause", onPause);
    video.addEventListener("ended", onEnd);
    return () => {
      video.removeEventListener("timeupdate", onTime);
      video.removeEventListener("pause", onPause);
      video.removeEventListener("ended", onEnd);
    };
  }, []);

  return (
    <video ref={videoRef} controls playsInline poster={grant.thumbnailUrl} aria-label={`Video: ${title}`}
           className="aspect-video w-full rounded-lg bg-black" controlsList="nodownload" onContextMenu={(e) => e.preventDefault()} />
  );
}
