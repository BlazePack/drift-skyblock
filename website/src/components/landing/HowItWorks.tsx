"use client";

import { motion } from "framer-motion";

const STEPS = [
  {
    n: "01",
    title: "Advertise",
    body: "Drift posts naturally-varied lowballing ads in the hub and blends in like a real player while it waits.",
  },
  {
    n: "02",
    title: "Host",
    body: "The moment visitors warp in, Drift returns to your island, opens the trade, and reads every item down to the last gem slot.",
  },
  {
    n: "03",
    title: "Negotiate",
    body: "The AI negotiator opens low, counters smart, and never crosses your max — closing deals a human would walk away from.",
  },
  {
    n: "04",
    title: "Profit",
    body: "Purchases are verified, logged, and queued for resale at the price the market will pay. Margin secured, next visitor please.",
  },
];

export default function HowItWorks() {
  return (
    <section
      id="how-it-works"
      className="relative border-y border-white/5 bg-white/[0.02] py-24 md:py-32"
    >
      <div className="absolute left-1/2 top-0 h-[300px] w-[600px] -translate-x-1/2 rounded-full bg-emerald-500/5 blur-[120px]" />
      <div className="relative mx-auto max-w-6xl px-6">
        <motion.div
          initial={{ opacity: 0, y: 20 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, margin: "-80px" }}
          transition={{ duration: 0.6 }}
          className="mx-auto mb-16 max-w-2xl text-center"
        >
          <p className="mb-3 text-xs font-bold uppercase tracking-[0.25em] text-emerald-400">
            The loop
          </p>
          <h2 className="text-3xl font-extrabold tracking-tight md:text-5xl">
            Four steps. <span className="text-gradient">Zero effort.</span>
          </h2>
        </motion.div>

        <div className="grid gap-5 md:grid-cols-4">
          {STEPS.map((s, i) => (
            <motion.div
              key={s.n}
              initial={{ opacity: 0, y: 24 }}
              whileInView={{ opacity: 1, y: 0 }}
              viewport={{ once: true, margin: "-40px" }}
              transition={{ delay: i * 0.12, duration: 0.55 }}
              className="relative rounded-2xl border border-white/5 bg-zinc-900/50 p-6"
            >
              <span className="font-mono text-4xl font-extrabold text-emerald-400/20">
                {s.n}
              </span>
              <h3 className="mb-2 mt-3 text-lg font-bold">{s.title}</h3>
              <p className="text-sm leading-relaxed text-zinc-400">{s.body}</p>
              {i < STEPS.length - 1 && (
                <svg
                  viewBox="0 0 24 24"
                  fill="none"
                  className="absolute -right-4 top-1/2 hidden h-5 w-5 -translate-y-1/2 text-emerald-400/40 md:block"
                >
                  <path
                    d="M5 12h14m-6-6 6 6-6 6"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  />
                </svg>
              )}
            </motion.div>
          ))}
        </div>
      </div>
    </section>
  );
}
