"use client";

import { motion } from "framer-motion";
import { BuyButton } from "@/components/AuthButtons";

const INCLUDED = [
  "Full lowballing autopilot — hub ads, hosting, trades",
  "AI negotiator tuned to your style and language",
  "Precision appraisals on every item, in real time",
  "Scam Shield trade verification",
  "Live trade HUD with profit projections",
  "Hands-free resale pricing",
  "All future updates while subscribed",
  "Priority support on Discord",
];

export default function Pricing({
  priceLabel,
  interval,
  signedIn,
}: {
  priceLabel: string;
  interval: string;
  signedIn: boolean;
}) {
  return (
    <section id="pricing" className="relative mx-auto max-w-6xl px-6 py-24 md:py-32">
      <div className="absolute left-1/2 top-1/3 h-[400px] w-[700px] -translate-x-1/2 rounded-full bg-emerald-500/10 blur-[140px]" />

      <motion.div
        initial={{ opacity: 0, y: 20 }}
        whileInView={{ opacity: 1, y: 0 }}
        viewport={{ once: true, margin: "-80px" }}
        transition={{ duration: 0.6 }}
        className="relative mx-auto mb-14 max-w-2xl text-center"
      >
        <p className="mb-3 text-xs font-bold uppercase tracking-[0.25em] text-emerald-400">
          Pricing
        </p>
        <h2 className="text-3xl font-extrabold tracking-tight md:text-5xl">
          One plan. <span className="text-gradient">Everything included.</span>
        </h2>
        <p className="mt-4 text-zinc-400">
          Most users make the subscription back in their first session. Cancel
          anytime from your dashboard.
        </p>
      </motion.div>

      <motion.div
        initial={{ opacity: 0, y: 30, scale: 0.97 }}
        whileInView={{ opacity: 1, y: 0, scale: 1 }}
        viewport={{ once: true, margin: "-60px" }}
        transition={{ duration: 0.65 }}
        className="card-glow relative mx-auto max-w-lg rounded-3xl bg-zinc-900/80 p-8 backdrop-blur md:p-10"
      >
        <div className="absolute -top-3 left-1/2 -translate-x-1/2 rounded-full bg-emerald-400 px-4 py-1 text-xs font-bold text-emerald-950">
          DRIFT FULL ACCESS
        </div>

        <div className="mt-2 flex items-end justify-center gap-2">
          <span className="text-6xl font-extrabold tracking-tight">
            {priceLabel}
          </span>
          <span className="pb-2 text-zinc-500">/ {interval}</span>
        </div>

        <ul className="mt-8 space-y-3">
          {INCLUDED.map((item) => (
            <li key={item} className="flex items-start gap-3 text-sm text-zinc-300">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400"
              >
                <path
                  d="m5 13 4 4L19 7"
                  stroke="currentColor"
                  strokeWidth="2.4"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
              {item}
            </li>
          ))}
        </ul>

        <BuyButton
          signedIn={signedIn}
          className="mt-9 w-full rounded-xl bg-emerald-400 py-4 text-sm font-bold text-emerald-950 transition hover:bg-emerald-300 disabled:opacity-60"
        >
          Subscribe with card or crypto
        </BuyButton>

        <p className="mt-4 text-center font-mono text-[11px] text-zinc-600">
          Secured by Stripe · Sign in with Discord required · License bound to
          your PC
        </p>
      </motion.div>
    </section>
  );
}
