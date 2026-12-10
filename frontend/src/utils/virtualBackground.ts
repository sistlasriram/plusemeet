export type VirtualBackgroundMode = 'none' | 'blur' | 'studio';

interface SelfieSegmentationLike {
  setOptions: (opts: { modelSelection: number }) => void;
  onResults: (cb: (results: { segmentationMask?: CanvasImageSource; image: CanvasImageSource }) => void) => void;
  send: (input: { image: HTMLVideoElement }) => Promise<void>;
  close: () => Promise<void>;
}

/**
 * Applies background blur or studio backdrop to a camera MediaStream via HTML5 Canvas.
 * Uses MediaPipe SelfieSegmentation when loaded, with a clean canvas fallback if offline.
 */
export async function createProcessedVideoTrack(
  rawStream: MediaStream,
  mode: VirtualBackgroundMode
): Promise<{ stream: MediaStream; stop: () => void }> {
  if (mode === 'none') {
    return { stream: rawStream, stop: () => {} };
  }

  const video = document.createElement('video');
  video.srcObject = rawStream;
  video.muted = true;
  video.playsInline = true;
  await video.play().catch(() => {});

  const canvas = document.createElement('canvas');
  canvas.width = 640;
  canvas.height = 360;
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    return { stream: rawStream, stop: () => {} };
  }

  let running = true;
  let segmenter: SelfieSegmentationLike | null = null;

  try {
    const mpUrl = 'https://cdn.jsdelivr.net/npm/@mediapipe/selfie_segmentation/selfie_segmentation.js';
    const mod = (await import(/* @vite-ignore */ mpUrl)) as {
      SelfieSegmentation?: new (cfg: { locateFile: (f: string) => string }) => SelfieSegmentationLike;
    };
    if (mod?.SelfieSegmentation) {
      segmenter = new mod.SelfieSegmentation({
        locateFile: (file: string) =>
          `https://cdn.jsdelivr.net/npm/@mediapipe/selfie_segmentation/${file}`,
      });
      segmenter.setOptions({ modelSelection: 1 });
      segmenter.onResults((results) => {
        if (!running || !ctx) return;
        ctx.save();
        ctx.clearRect(0, 0, canvas.width, canvas.height);
        if (results.segmentationMask) {
          ctx.drawImage(results.segmentationMask, 0, 0, canvas.width, canvas.height);
          ctx.globalCompositeOperation = 'source-in';
          ctx.drawImage(results.image, 0, 0, canvas.width, canvas.height);
          ctx.globalCompositeOperation = 'destination-over';
        }
        if (mode === 'blur') {
          ctx.filter = 'blur(12px)';
          ctx.drawImage(results.image, 0, 0, canvas.width, canvas.height);
        } else {
          const grad = ctx.createLinearGradient(0, 0, canvas.width, canvas.height);
          grad.addColorStop(0, '#0f172a');
          grad.addColorStop(1, '#064e3b');
          ctx.fillStyle = grad;
          ctx.fillRect(0, 0, canvas.width, canvas.height);
        }
        ctx.restore();
      });
    }
  } catch {
    segmenter = null;
  }

  const renderFrame = async () => {
    if (!running) return;
    if (video.readyState >= 2) {
      if (segmenter) {
        try {
          await segmenter.send({ image: video });
        } catch {
          ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
        }
      } else {
        ctx.save();
        if (mode === 'blur') {
          ctx.filter = 'blur(4px) brightness(0.95)';
          ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
        } else {
          ctx.fillStyle = '#0f172a';
          ctx.fillRect(0, 0, canvas.width, canvas.height);
          ctx.globalAlpha = 0.94;
          ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
        }
        ctx.restore();
      }
    }
    if (running) {
      requestAnimationFrame(() => void renderFrame());
    }
  };
  void renderFrame();

  const canvasStream = canvas.captureStream(24);
  const outStream = new MediaStream([
    ...canvasStream.getVideoTracks(),
    ...rawStream.getAudioTracks(),
  ]);

  return {
    stream: outStream,
    stop: () => {
      running = false;
      canvasStream.getTracks().forEach((t) => t.stop());
      if (segmenter) {
        void segmenter.close().catch(() => {});
      }
    },
  };
}
