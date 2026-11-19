"use client";

import { motion } from "framer-motion";
import NegotiationDemo from "./NegotiationDemo";

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  show: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { duration: 0.55, delay: i * 0.1, ease: "easeOut" as const },
  }),
};

export default function Hero({ priceLabel }: { priceLabel: string }) {
  return (
    <section className="relative overflow-hidden pt-28 pb-16 md:pt-36 md:pb-24">
      <div className="grid-bg absolute inset-0" />
      <div className="absolute -top-32 left-1/2 h-[420px] w-[720px] -translate-x-1/2 rounded-full bg-lavender/10 blur-[130px]" />
      <div className="absolute top-48 -right-24 h-[280px] w-[280px] rounded-full bg-mauve/10 blur-[110px]" />

      <div className="relative mx-auto grid max-w-6xl items-center gap-12 px-6 lg:grid-cols-2">
        <div>
          <motion.p
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={0}
            className="mb-4 text-xs font-semibold uppercase tracking-[0.22em] text-lavender"
          >
            SkyBlock lowballing autopilot
          </motion.p>

          <motion.h1
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={1}
            className="text-4xl font-semibold leading-[1.1] tracking-tight text-text sm:text-5xl md:text-6xl"
          >
            Drift
            <span className="text-gradient">.</span>
          </motion.h1>

          <motion.p
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={2}
            className="mt-5 max-w-xl text-lg leading-relaxed text-subtext0"
          >
            Advertise in the hub, host on your island, price every item against
            the market, and let the negotiator close — so the loop keeps running
            while you are AFK.
          </motion.p>

          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={3}
            className="mt-8 flex flex-wrap items-center gap-3"
          >
            <a
              href="#pricing"
              className="inline-flex items-center gap-2 rounded-[5px] bg-lavender px-6 py-3 text-sm font-semibold text-crust transition hover:bg-mauve"
            >
              Get Drift — {priceLabel}/mo
              <svg viewBox="0 0 24 24" fill="none" className="h-4 w-4">
                <path
                  d="M5 12h14m-6-6 6 6-6 6"
                  stroke="currentColor"
                  strokeWidth="2.2"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            </a>
            <a
              href="#how-it-works"
              className="inline-flex items-center gap-2 rounded-[5px] border border-lavender/20 bg-mantle px-6 py-3 text-sm font-semibold text-subtext1 transition hover:border-lavender/40 hover:text-text"
            >
              See the loop
            </a>
          </motion.div>

          <motion.p
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={4}
            className="mt-5 font-mono text-xs text-overlay0"
          >
            Cancel anytime · Card or crypto · Discord-linked license
          </motion.p>
        </div>

        <motion.div
          initial={{ opacity: 0, y: 24 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.65, delay: 0.25, ease: "easeOut" }}
          className="relative flex justify-center lg:justify-end"
        >
          <div className="animate-float w-full max-w-md">
            <NegotiationDemo />
          </div>
        </motion.div>
      </div>
    </section>
  );
}
