import { useEffect, useRef } from "react";

interface OrbSpec {
  baseX: number;
  baseY: number;
  ampX: number;
  ampY: number;
  speedX: number;
  speedY: number;
  radiusRatio: number;
  color: string;
  phase: number;
}

interface Droplet {
  x: number;
  y: number;
  r: number;
  speed: number;
  alpha: number;
  driftPhase: number;
}

const ORBS: OrbSpec[] = [
  {
    baseX: 0.16,
    baseY: 0.14,
    ampX: 0.08,
    ampY: 0.06,
    speedX: 0.18,
    speedY: 0.13,
    radiusRatio: 0.56,
    color: "rgba(47, 124, 246, 0.15)",
    phase: 0.4,
  },
  {
    baseX: 0.84,
    baseY: 0.22,
    ampX: 0.07,
    ampY: 0.08,
    speedX: 0.14,
    speedY: 0.17,
    radiusRatio: 0.52,
    color: "rgba(124, 58, 237, 0.14)",
    phase: 2.1,
  },
  {
    baseX: 0.72,
    baseY: 0.84,
    ampX: 0.09,
    ampY: 0.05,
    speedX: 0.12,
    speedY: 0.16,
    radiusRatio: 0.54,
    color: "rgba(217, 108, 184, 0.16)",
    phase: 4.0,
  },
  {
    baseX: 0.22,
    baseY: 0.78,
    ampX: 0.06,
    ampY: 0.07,
    speedX: 0.15,
    speedY: 0.11,
    radiusRatio: 0.46,
    color: "rgba(6, 182, 212, 0.12)",
    phase: 5.2,
  },
];

function createDroplets(count: number): Droplet[] {
  return Array.from({ length: count }, (_, idx) => ({
    x: ((idx * 0.173) % 1 + 0.04) % 1,
    y: ((idx * 0.291) % 1),
    r: 10 + (idx % 5) * 9,
    speed: 0.008 + (idx % 4) * 0.0035,
    alpha: 0.18 + (idx % 3) * 0.09,
    driftPhase: idx * 1.13,
  }));
}

export function CinematicStudioBackground() {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const reducedMotion = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches ?? false;
    const droplets = createDroplets(14);
    let rafId = 0;
    let width = window.innerWidth;
    let height = window.innerHeight;

    const resize = () => {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      width = window.innerWidth;
      height = window.innerHeight;
      canvas.width = Math.max(1, Math.floor(width * dpr));
      canvas.height = Math.max(1, Math.floor(height * dpr));
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    const drawFrame = (tSec: number) => {
      // Base pearl-white studio gradient
      const bg = ctx.createLinearGradient(0, 0, width, height);
      bg.addColorStop(0, "#FFFFFF");
      bg.addColorStop(0.45, "#F8F9FE");
      bg.addColorStop(0.8, "#F2F5FF");
      bg.addColorStop(1, "#FCEEF7");
      ctx.fillStyle = bg;
      ctx.fillRect(0, 0, width, height);

      const minDim = Math.max(width, height);

      // Slow-drifting liquid color pools
      for (const orb of ORBS) {
        const cx = (orb.baseX + Math.sin(tSec * orb.speedX + orb.phase) * orb.ampX) * width;
        const cy = (orb.baseY + Math.cos(tSec * orb.speedY + orb.phase) * orb.ampY) * height;
        const radius = minDim * orb.radiusRatio;
        const grad = ctx.createRadialGradient(cx, cy, 0, cx, cy, radius);
        grad.addColorStop(0, orb.color);
        grad.addColorStop(0.55, orb.color.replace(/0\.\d+\)$/, "0.06)"));
        grad.addColorStop(1, "rgba(255, 255, 255, 0)");
        ctx.fillStyle = grad;
        ctx.beginPath();
        ctx.arc(cx, cy, radius, 0, Math.PI * 2);
        ctx.fill();
      }

      // Three flowing iridescent refraction ribbons
      const ribbons = [
        { yFrac: 0.28, amp: 34, freq: 1.5, phase: 0.0, color: "rgba(96, 165, 250, 0.20)", width: 2.2 },
        { yFrac: 0.56, amp: 42, freq: 1.2, phase: 2.1, color: "rgba(167, 139, 250, 0.18)", width: 2.0 },
        { yFrac: 0.78, amp: 28, freq: 1.8, phase: 4.0, color: "rgba(217, 108, 184, 0.16)", width: 1.8 },
      ];
      for (const r of ribbons) {
        ctx.beginPath();
        const baseY = height * r.yFrac;
        for (let x = 0; x <= width; x += 24) {
          const nx = x / Math.max(width, 1);
          const y =
            baseY +
            Math.sin(nx * Math.PI * 2 * r.freq + tSec * 0.35 + r.phase) * r.amp +
            Math.cos(nx * Math.PI * 1.4 - tSec * 0.22 + r.phase) * (r.amp * 0.45);
          if (x === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.strokeStyle = r.color;
        ctx.lineWidth = r.width;
        ctx.stroke();
      }

      // Subtle rising water-droplet reflections
      for (const d of droplets) {
        const yNorm = reducedMotion ? d.y : ((d.y - tSec * d.speed) % 1 + 1) % 1;
        const xNorm = reducedMotion ? d.x : d.x + Math.sin(tSec * 0.4 + d.driftPhase) * 0.014;
        const px = xNorm * width;
        const py = yNorm * height;

        const g = ctx.createRadialGradient(px - d.r * 0.28, py - d.r * 0.28, 1, px, py, d.r);
        g.addColorStop(0, `rgba(255, 255, 255, ${(d.alpha * 1.35).toFixed(3)})`);
        g.addColorStop(0.65, `rgba(230, 243, 255, ${(d.alpha * 0.45).toFixed(3)})`);
        g.addColorStop(1, "rgba(167, 139, 250, 0)");

        ctx.fillStyle = g;
        ctx.beginPath();
        ctx.arc(px, py, d.r, 0, Math.PI * 2);
        ctx.fill();

        ctx.strokeStyle = `rgba(255, 255, 255, ${(d.alpha * 1.1).toFixed(3)})`;
        ctx.lineWidth = 0.8;
        ctx.stroke();
      }
    };

    resize();
    drawFrame(1.4);

    window.addEventListener("resize", resize);

    if (!reducedMotion) {
      const start = performance.now();
      const loop = (now: number) => {
        drawFrame((now - start) / 1000);
        rafId = window.requestAnimationFrame(loop);
      };
      rafId = window.requestAnimationFrame(loop);
    }

    return () => {
      window.removeEventListener("resize", resize);
      if (rafId) window.cancelAnimationFrame(rafId);
    };
  }, []);

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none fixed inset-0 -z-10 h-full w-full"
    />
  );
}
