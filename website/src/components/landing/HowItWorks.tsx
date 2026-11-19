"use client";

import { motion } from "framer-motion";

const STEPS = [
  {
    n: "01",
    title: "Advertise",
    body: "Posts varied hub ads and waits for visitors without looking like a bot stuck in place.",
  },
  {
    n: "02",
    title: "Host",
    body: "Warps home, opens the trade, and reads every item — enchants, stars, gems, the lot.",
  },
  {
    n: "03",
    title: "Negotiate",
    body: "Opens low, counters smart, stays under your max. Short chat, real margins.",
  },
  {
    n: "04",
    title: "Profit",
    body: "Verifies the buy, logs it, and queues AH resale at the priced target.",
  },
];

export default function HowItWorks() {
  return (
    <section
      id="how-it-works"
      className="relative border-y border-lavender/10 bg-mantle/30 py-20 md:py-28"
    >
      <div className="absolute left-1/2 top-0 h-[260px] w-[520px] -translate-x-1/2 rounded-full bg-lavender/5 blur-[110px]" />
      <div className="relative mx-auto max-w-6xl px-6">
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, margin: "-80px" }}
          transition={{ duration: 0.5 }}
          className="mx-auto mb-14 max-w-2xl text-center"
        >
          <p className="mb-3 text-xs font-semibold uppercase tracking-[0.22em] text-lavender">
            The loop
          </p>
          <h2 className="text-3xl font-semibold tracking-tight text-text md:text-4xl">
            Four steps. Zero babysitting.
          </h2>
        </motion.div>

        <div className="grid gap-4 md:grid-cols-4">
          {STEPS.map((s, i) => (
            <motion.div
              key={s.n}
              initial={{ opacity: 0, y: 18 }}
              whileInView={{ opacity: 1, y: 0 }}
              viewport={{ once: true, margin: "-40px" }}
              transition={{ delay: i * 0.1, duration: 0.45 }}
              className="panel relative p-5"
            >
              <span className="font-mono text-3xl font-semibold text-lavender/25">
                {s.n}
              </span>
              <h3 className="mb-1.5 mt-2 text-lg font-semibold text-text">{s.title}</h3>
              <p className="text-sm leading-relaxed text-subtext0">{s.body}</p>
            </motion.div>
          ))}
        </div>
      </div>
    </section>
  );
}
