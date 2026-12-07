import { useEffect, useRef } from 'react';
import { api } from '../lib/api';
import { decodeStitches, EventType } from '../lib/stitches';

const PALETTE = ['#C89B3C', '#2F6B35', '#E07A2E', '#D9628F', '#2F55A4', '#8A3B2E', '#5FA8A1', '#7B4FA0'];

/** Small preview in the files list (spec: User flow step 2). */
export function Thumbnail({ id, width = 72, height = 40 }: { id: string; width?: number; height?: number }) {
  const ref = useRef<HTMLCanvasElement>(null);
  useEffect(() => {
    let live = true;
    api.stitches(id).then((buf) => {
      const c = ref.current;
      const ctx = c?.getContext('2d');
      if (!live || !c || !ctx) return;
      const st = decodeStitches(buf);
      const [x0, y0, x1, y1] = st.bounds;
      const s = Math.min((width - 4) / Math.max(1, x1 - x0), (height - 4) / Math.max(1, y1 - y0));
      const ox = (width - (x1 - x0) * s) / 2 - x0 * s;
      const oy = (height - (y1 - y0) * s) / 2 - y0 * s;
      ctx.clearRect(0, 0, width, height);
      ctx.lineWidth = 1;
      let stop = -1;
      for (let i = 1; i < st.count; i++) {
        if (st.type[i] !== EventType.STITCH) continue;
        if (st.stop[i] !== stop) {
          stop = st.stop[i];
          ctx.strokeStyle = PALETTE[stop % PALETTE.length];
        }
        ctx.beginPath();
        ctx.moveTo(st.x[i - 1] * s + ox, st.y[i - 1] * s + oy);
        ctx.lineTo(st.x[i] * s + ox, st.y[i] * s + oy);
        ctx.stroke();
      }
    }).catch(() => { /* preview is optional */ });
    return () => { live = false; };
  }, [id, width, height]);
  return <canvas ref={ref} width={width} height={height} aria-hidden="true"
                 style={{ background: 'var(--canvas)', borderRadius: 4 }} />;
}
