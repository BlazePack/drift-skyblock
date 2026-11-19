"use client";

import { motion } from "framer-motion";
import { BuyButton } from "@/components/AuthButtons";

const INCLUDED = [
  "Full lowballing autopilot — hub ads, hosting, trades",
  "AI negotiator tuned to your style",
  "Live appraisals on every item",
  "Scam Shield trade verification",
  "Trade HUD with profit projections",
  "Resale pricing after every buy",
  "Updates while subscribed",
  "Discord support",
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
    <section id="pricing" className="relative mx-auto max-w-6xl px-6 py-20 md:py-28">
      <div className="absolute left-1/2 top-1/3 h-[360px] w-[620px] -translate-x-1/2 rounded-full bg-lavender/8 blur-[130px]" />

      <motion.div
        initial={{ opacity: 0, y: 16 }}
        whileInView={{ opacity: 1, y: 0 }}
        viewport={{ once: true, margin: "-80px" }}
        transition={{ duration: 0.5 }}
        className="relative mx-auto mb-12 max-w-2xl text-center"
      >
        <p className="mb-3 text-xs font-semibold uppercase tracking-[0.22em] text-lavender">
          Pricing
        </p>
        <h2 className="text-3xl font-semibold tracking-tight text-text md:text-4xl">
          One plan. Full access.
        </h2>
        <p className="mt-3 text-subtext0">
          Cancel anytime from your dashboard.
        </p>
      </motion.div>

      <motion.div
        initial={{ opacity: 0, y: 22 }}
        whileInView={{ opacity: 1, y: 0 }}
        viewport={{ once: true, margin: "-60px" }}
        transition={{ duration: 0.55 }}
        className="panel relative mx-auto max-w-lg p-8 backdrop-blur md:p-10"
      >
        <div className="absolute -top-3 left-1/2 -translate-x-1/2 rounded-[5px] bg-lavender px-3 py-1 text-xs font-semibold text-crust">
          DRIFT FULL ACCESS
        </div>

        <div className="mt-2 flex items-end justify-center gap-2">
          <span className="text-5xl font-semibold tracking-tight text-text md:text-6xl">
            {priceLabel}
          </span>
          <span className="pb-2 text-subtext0">/ {interval}</span>
        </div>

        <ul className="mt-8 space-y-2.5">
          {INCLUDED.map((item) => (
            <li key={item} className="flex items-start gap-3 text-sm text-subtext1">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                className="mt-0.5 h-4 w-4 shrink-0 text-lavender"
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
          className="mt-8 w-full rounded-[5px] bg-lavender py-3.5 text-sm font-semibold text-crust transition hover:bg-mauve disabled:opacity-60"
        >
          Subscribe with card or crypto
        </BuyButton>

        <p className="mt-4 text-center font-mono text-[11px] text-overlay0">
          Stripe · Discord sign-in · License bound to your PC
        </p>
      </motion.div>
    </section>
  );
}
