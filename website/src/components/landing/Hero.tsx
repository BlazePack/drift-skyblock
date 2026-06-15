"use client";

import { motion } from "framer-motion";
import NegotiationDemo from "./NegotiationDemo";

const fadeUp = {
  hidden: { opacity: 0, y: 24 },
  show: (i: number) => ({
    opacity: 1,
    y: 0,
    transition: { duration: 0.6, delay: i * 0.12, ease: "easeOut" as const },
  }),
};

export default function Hero({ priceLabel }: { priceLabel: string }) {
  return (
    <section className="relative overflow-hidden pt-32 pb-20 md:pt-40 md:pb-28">
      {/* backdrop */}
      <div className="grid-bg absolute inset-0" />
      <div className="absolute -top-40 left-1/2 h-[480px] w-[820px] -translate-x-1/2 rounded-full bg-emerald-500/15 blur-[140px]" />
      <div className="absolute top-40 -right-40 h-[360px] w-[360px] rounded-full bg-violet-600/10 blur-[120px] animate-pulse-glow" />

      <div className="relative mx-auto grid max-w-6xl items-center gap-14 px-6 lg:grid-cols-2">
        <div>
          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={0}
            className="mb-6 inline-flex items-center gap-2 rounded-full border border-emerald-400/20 bg-emerald-400/10 px-4 py-1.5 text-xs font-semibold text-emerald-300"
          >
            <span className="relative flex h-2 w-2">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-75" />
              <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-400" />
            </span>
            The SkyBlock lowballing autopilot
          </motion.div>

          <motion.h1
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={1}
            className="text-4xl font-extrabold leading-[1.08] tracking-tight sm:text-5xl md:text-6xl"
          >
            Your island prints coins
            <br />
            <span className="text-gradient">while you sleep.</span>
          </motion.h1>

          <motion.p
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={2}
            className="mt-6 max-w-xl text-lg leading-relaxed text-zinc-400"
          >
            Drift advertises in the hub, hosts lowballers on your island,
            appraises every item to the coin, and negotiates deals for you with
            an AI that never gets tired, never gets scammed, and never misses a
            flip.
          </motion.p>

          <motion.div
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={3}
            className="mt-9 flex flex-wrap items-center gap-4"
          >
            <a
              href="#pricing"
              className="group relative inline-flex items-center gap-2 overflow-hidden rounded-xl bg-emerald-400 px-7 py-3.5 text-sm font-bold text-emerald-950 transition hover:bg-emerald-300"
            >
              Get Drift — {priceLabel}/mo
              <svg
                viewBox="0 0 24 24"
                fill="none"
                className="h-4 w-4 transition-transform group-hover:translate-x-1"
              >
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
              className="inline-flex items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-7 py-3.5 text-sm font-semibold text-zinc-200 transition hover:bg-white/10"
            >
              See it in action
            </a>
          </motion.div>

          <motion.p
            variants={fadeUp}
            initial="hidden"
            animate="show"
            custom={4}
            className="mt-6 font-mono text-xs text-zinc-600"
          >
            Cancel anytime · Pay by card or crypto · Discord-linked license
          </motion.p>
        </div>

        <motion.div
          initial={{ opacity: 0, scale: 0.95, y: 30 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          transition={{ duration: 0.7, delay: 0.35, ease: "easeOut" }}
          className="relative flex justify-center lg:justify-end"
        >
          <div className="animate-float">
            <NegotiationDemo />
          </div>

          <motion.div
            initial={{ opacity: 0, x: 20 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ delay: 1, duration: 0.6 }}
            className="absolute -left-2 top-8 hidden rounded-xl border border-white/10 bg-zinc-900/90 px-4 py-3 shadow-xl backdrop-blur md:block animate-float-slow"
          >
            <p className="font-mono text-[10px] uppercase tracking-widest text-zinc-500">
              Anchor price
            </p>
            <p className="text-lg font-bold text-emerald-300">1.18B</p>
          </motion.div>

          <motion.div
            initial={{ opacity: 0, x: -20 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ delay: 1.25, duration: 0.6 }}
            className="absolute -bottom-12 right-2 hidden rounded-xl border border-white/10 bg-zinc-900/90 px-4 py-3 shadow-xl backdrop-blur md:block animate-float"
          >
            <p className="font-mono text-[10px] uppercase tracking-widest text-zinc-500">
              Margin locked
            </p>
            <p className="text-lg font-bold text-emerald-300">+230M</p>
          </motion.div>
        </motion.div>
      </div>
    </section>
  );
}
