"use client";

import { useEffect, useRef, useState } from "react";
import { motion, useInView } from "framer-motion";

function Counter({
  target,
  suffix,
  duration = 1.6,
}: {
  target: number;
  suffix: string;
  duration?: number;
}) {
  const ref = useRef<HTMLSpanElement>(null);
  const inView = useInView(ref, { once: true, margin: "-60px" });
  const [value, setValue] = useState(0);

  useEffect(() => {
    if (!inView) return;
    const start = performance.now();
    let raf: number;
    const tick = (now: number) => {
      const t = Math.min((now - start) / (duration * 1000), 1);
      const eased = 1 - Math.pow(1 - t, 3);
      setValue(Math.round(target * eased));
      if (t < 1) raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [inView, target, duration]);

  return (
    <span ref={ref}>
      {value.toLocaleString()}
      {suffix}
    </span>
  );
}

const STATS = [
  { target: 24, suffix: "/7", label: "Grinding while you're AFK" },
  { target: 10000, suffix: "+", label: "Market comps scanned per item" },
  { target: 400, suffix: "ms", label: "From trade open to exact price" },
  { target: 0, suffix: "", label: "Scams that slip through", literal: "Zero" },
];

export default function Stats() {
  return (
    <section className="relative border-y border-white/5 bg-white/[0.02]">
      <div className="mx-auto grid max-w-6xl grid-cols-2 gap-px px-6 py-14 md:grid-cols-4">
        {STATS.map((s, i) => (
          <motion.div
            key={s.label}
            initial={{ opacity: 0, y: 16 }}
            whileInView={{ opacity: 1, y: 0 }}
            viewport={{ once: true, margin: "-60px" }}
            transition={{ delay: i * 0.1, duration: 0.5 }}
            className="px-4 py-3 text-center"
          >
            <p className="text-3xl font-extrabold tracking-tight text-emerald-300 md:text-4xl">
              {s.literal ? s.literal : <Counter target={s.target} suffix={s.suffix} />}
            </p>
            <p className="mt-2 text-sm text-zinc-500">{s.label}</p>
          </motion.div>
        ))}
      </div>
    </section>
  );
}
