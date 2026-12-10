import { PointerEvent, useEffect, useRef, useState } from 'react';
import { Eraser } from 'lucide-react';
import { WsEvent } from '../types';

interface WhiteboardPanelProps {
  meetingCode: string;
  onEmit: (payload: Record<string, unknown>) => void;
}

export function WhiteboardPanel({ meetingCode, onEmit }: WhiteboardPanelProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const drawingRef = useRef(false);
  const lastPointRef = useRef<{ x: number; y: number } | null>(null);
  const [color, setColor] = useState('#34d399');

  function drawLine(x1: number, y1: number, x2: number, y2: number, strokeColor: string) {
    const ctx = canvasRef.current?.getContext('2d');
    if (!ctx) return;
    ctx.strokeStyle = strokeColor;
    ctx.lineWidth = 3;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(x1, y1);
    ctx.lineTo(x2, y2);
    ctx.stroke();
  }

  function clearCanvas() {
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext('2d');
    if (!canvas || !ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
  }

  useEffect(() => {
    const handler = (ev: Event) => {
      const evt = (ev as CustomEvent<WsEvent>).detail;
      if (!evt || evt.type !== 'WHITEBOARD_EVENT' || evt.chatId !== meetingCode) return;
      const data = evt.payload as {
        action?: string;
        x1?: number;
        y1?: number;
        x2?: number;
        y2?: number;
        color?: string;
      };
      if (data.action === 'clear') {
        clearCanvas();
      } else if (
        data.action === 'draw' &&
        typeof data.x1 === 'number' &&
        typeof data.y1 === 'number' &&
        typeof data.x2 === 'number' &&
        typeof data.y2 === 'number'
      ) {
        drawLine(data.x1, data.y1, data.x2, data.y2, data.color ?? '#34d399');
      }
    };
    window.addEventListener('pulsemeet:ws-event', handler);
    return () => window.removeEventListener('pulsemeet:ws-event', handler);
  }, [meetingCode]);

  function getPoint(e: PointerEvent<HTMLCanvasElement>) {
    const canvas = canvasRef.current;
    if (!canvas) return { x: 0, y: 0 };
    const rect = canvas.getBoundingClientRect();
    return {
      x: ((e.clientX - rect.left) * canvas.width) / rect.width,
      y: ((e.clientY - rect.top) * canvas.height) / rect.height,
    };
  }

  function handlePointerDown(e: PointerEvent<HTMLCanvasElement>) {
    drawingRef.current = true;
    lastPointRef.current = getPoint(e);
  }

  function handlePointerMove(e: PointerEvent<HTMLCanvasElement>) {
    if (!drawingRef.current || !lastPointRef.current) return;
    const next = getPoint(e);
    drawLine(lastPointRef.current.x, lastPointRef.current.y, next.x, next.y, color);
    onEmit({
      meetingCode,
      action: 'draw',
      x1: lastPointRef.current.x,
      y1: lastPointRef.current.y,
      x2: next.x,
      y2: next.y,
      color,
    });
    lastPointRef.current = next;
  }

  function handlePointerUp() {
    drawingRef.current = false;
    lastPointRef.current = null;
  }

  return (
    <aside className="w-96 border-l border-slate-800 bg-slate-900 flex flex-col p-3 gap-2">
      <div className="flex items-center justify-between">
        <span className="text-xs font-semibold uppercase tracking-wider text-slate-300">
          Collaborative Whiteboard
        </span>
        <div className="flex items-center gap-2">
          <input
            type="color"
            value={color}
            onChange={(e) => setColor(e.target.value)}
            className="h-6 w-6 rounded border border-slate-700 bg-transparent cursor-pointer"
          />
          <button
            type="button"
            onClick={() => {
              clearCanvas();
              onEmit({ meetingCode, action: 'clear' });
            }}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-700 px-2 py-1 text-xs text-slate-300 hover:bg-slate-800"
          >
            <Eraser className="h-3.5 w-3.5" /> Clear
          </button>
        </div>
      </div>
      <canvas
        ref={canvasRef}
        width={640}
        height={480}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerLeave={handlePointerUp}
        className="w-full flex-1 rounded-xl border border-slate-700 bg-slate-950 touch-none cursor-crosshair"
      />
    </aside>
  );
}
