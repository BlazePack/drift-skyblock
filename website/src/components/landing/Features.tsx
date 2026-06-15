"use client";

import { motion } from "framer-motion";

const FEATURES = [
  {
    title: "Full Autopilot",
    body: "Drift warps to the hub, advertises like a real player, watches for visitors, and pulls you back to the island the moment a lowballer shows up. You don't touch a key.",
    icon: (
      <path
        d="M12 3v3m0 12v3m9-9h-3M6 12H3m13.5-6.5L14 8m-4 8-2.5 2.5M16.5 18.5 14 16m-4-8L7.5 5.5"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
      />
    ),
  },
  {
    title: "AI Negotiator",
    body: "A negotiator that talks like you, haggles like a veteran trader, and closes at the best possible price — in whatever language and style you configure.",
    icon: (
      <path
        d="M8 10h8m-8 4h5m-9 6V7a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3H8l-4 3z"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    ),
  },
  {
    title: "Precision Pricing Engine",
    body: "Every enchant, star, gem, and attribute is appraised against thousands of recent sales in under half a second. Drift knows what an item is worth before the trade window finishes opening.",
    icon: (
      <path
        d="M3 17l5-5 4 4 8-8m0 0v5m0-5h-5"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    ),
  },
  {
    title: "Scam Shield",
    body: "Items are fingerprinted and re-verified at the moment of payment. Swap-out scams, fake stars, last-second switches — every trick in the book bounces off.",
    icon: (
      <path
        d="M12 3l8 4v5c0 5-3.5 8-8 9-4.5-1-8-4-8-9V7l8-4zm-3 9 2 2 4-4"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    ),
  },
  {
    title: "Hands-Free Reselling",
    body: "Everything you buy is logged with its target resale price and queued for the auction house at the number the market will actually pay. Buy low, list smart, repeat.",
    icon: (
      <path
        d="M4 7h16M4 7l2 13h12l2-13M4 7l2-3h12l2 3m-9 5v5m4-5v5"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    ),
  },
  {
    title: "Live Trade HUD",
    body: "A clean overlay shows you what Drift is thinking in real time: appraisal, first offer, walk-away price, and projected profit on every single deal.",
    icon: (
      <path
        d="M4 5h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zm4 14h8m-4-3v3"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    ),
  },
];

export default function Features() {
  return (
    <section id="features" className="relative mx-auto max-w-6xl px-6 py-24 md:py-32">
      <motion.div
        initial={{ opacity: 0, y: 20 }}
        whileInView={{ opacity: 1, y: 0 }}
        viewport={{ once: true, margin: "-80px" }}
        transition={{ duration: 0.6 }}
        className="mx-auto mb-16 max-w-2xl text-center"
      >
        <p className="mb-3 text-xs font-bold uppercase tracking-[0.25em] text-emerald-400">
          What&apos;s inside
        </p>
        <h2 className="text-3xl font-extrabold tracking-tight md:text-5xl">
          An entire trading desk,
          <br />
          <span className="text-gradient">running on your island.</span>
        </h2>
      </motion.div>

      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {FEATURES.map((f, i) => (
          <motion.div
            key={f.title}
            initial={{ opacity: 0, y: 24 }}
            whileInView={{ opacity: 1, y: 0 }}
            viewport={{ once: true, margin: "-40px" }}
            transition={{ delay: (i % 3) * 0.1, duration: 0.55 }}
            whileHover={{ y: -6 }}
            className="card-glow group rounded-2xl bg-zinc-900/60 p-6 backdrop-blur transition-colors hover:bg-zinc-900/90"
          >
            <div className="mb-4 inline-flex h-11 w-11 items-center justify-center rounded-xl bg-emerald-400/10 text-emerald-300 transition group-hover:bg-emerald-400/20">
              <svg viewBox="0 0 24 24" fill="none" className="h-5 w-5">
                {f.icon}
              </svg>
            </div>
            <h3 className="mb-2 text-lg font-bold">{f.title}</h3>
            <p className="text-sm leading-relaxed text-zinc-400">{f.body}</p>
          </motion.div>
        ))}
      </div>
    </section>
  );
}
