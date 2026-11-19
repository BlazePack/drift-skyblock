"use client";

import { motion } from "framer-motion";

const FEATURES = [
  {
    title: "Full Autopilot",
    body: "Hub ads, visitor wait, island warp, and trade intake — the loop runs without babysitting.",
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
    body: "Short island chat in your style. Opens low, counters within your max, and never bleeds margin.",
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
    title: "Precision Pricing",
    body: "Enchants, stars, gems, and attributes matched against live and historical comps before the window settles.",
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
    body: "Items are fingerprinted and re-checked at payment. Swap-outs and last-second switches get refused.",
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
    title: "Hands-Free Resale",
    body: "Buys are logged with a target list price and queued for the AH at what the market will pay.",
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
    body: "Overlay shows appraisal, first offer, walk-away, and projected profit on every deal.",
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
    <section id="features" className="relative mx-auto max-w-6xl px-6 py-20 md:py-28">
      <motion.div
        initial={{ opacity: 0, y: 16 }}
        whileInView={{ opacity: 1, y: 0 }}
        viewport={{ once: true, margin: "-80px" }}
        transition={{ duration: 0.5 }}
        className="mx-auto mb-14 max-w-2xl text-center"
      >
        <p className="mb-3 text-xs font-semibold uppercase tracking-[0.22em] text-lavender">
          Features
        </p>
        <h2 className="text-3xl font-semibold tracking-tight text-text md:text-4xl">
          Everything the loop needs.
        </h2>
      </motion.div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {FEATURES.map((f, i) => (
          <motion.div
            key={f.title}
            initial={{ opacity: 0, y: 18 }}
            whileInView={{ opacity: 1, y: 0 }}
            viewport={{ once: true, margin: "-40px" }}
            transition={{ delay: (i % 3) * 0.08, duration: 0.45 }}
            className="panel-soft group p-5 transition hover:border-lavender/35"
          >
            <div className="mb-3 inline-flex h-10 w-10 items-center justify-center rounded-[5px] border border-lavender/15 bg-mantle text-lavender">
              <svg viewBox="0 0 24 24" fill="none" className="h-5 w-5">
                {f.icon}
              </svg>
            </div>
            <h3 className="mb-1.5 text-base font-semibold text-text">{f.title}</h3>
            <p className="text-sm leading-relaxed text-subtext0">{f.body}</p>
          </motion.div>
        ))}
      </div>
    </section>
  );
}
