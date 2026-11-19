"use client";

import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";

const FAQS = [
  {
    q: "How do I get the mod after subscribing?",
    a: "Sign in with Discord, subscribe, then download from your dashboard with your license key. Drop the JAR in your Fabric mods folder and paste the key once.",
  },
  {
    q: "Can I share the mod or my key?",
    a: "No. Licenses are bound to your Discord account and the first PC that runs them. Shared keys are refused.",
  },
  {
    q: "What if I get a new PC?",
    a: "Reset device binding from the dashboard once every 30 days. The next launch rebinds the license.",
  },
  {
    q: "How do payments work?",
    a: "Stripe handles cards. Crypto (USDC) is available where supported. Cancel anytime from the dashboard.",
  },
  {
    q: "What happens if I cancel?",
    a: "Access continues through the paid period, then the mod deactivates. Resubscribe anytime to pick up again.",
  },
  {
    q: "How does pricing work?",
    a: "Drift reads item attributes and matches them against live and historical market comps. The exact model stays private.",
  },
];

export default function FAQ() {
  const [open, setOpen] = useState<number | null>(0);

  return (
    <section id="faq" className="mx-auto max-w-3xl px-6 py-20 md:py-28">
      <motion.div
        initial={{ opacity: 0, y: 16 }}
        whileInView={{ opacity: 1, y: 0 }}
        viewport={{ once: true, margin: "-80px" }}
        transition={{ duration: 0.5 }}
        className="mb-10 text-center"
      >
        <p className="mb-3 text-xs font-semibold uppercase tracking-[0.22em] text-lavender">
          FAQ
        </p>
        <h2 className="text-3xl font-semibold tracking-tight text-text md:text-4xl">
          Questions, answered.
        </h2>
      </motion.div>

      <div className="space-y-2.5">
        {FAQS.map((f, i) => (
          <motion.div
            key={f.q}
            initial={{ opacity: 0, y: 12 }}
            whileInView={{ opacity: 1, y: 0 }}
            viewport={{ once: true, margin: "-30px" }}
            transition={{ delay: i * 0.04, duration: 0.4 }}
            className="panel overflow-hidden"
          >
            <button
              onClick={() => setOpen(open === i ? null : i)}
              className="flex w-full items-center justify-between px-5 py-4 text-left text-sm font-semibold text-text transition hover:bg-lavender/5"
            >
              {f.q}
              <motion.svg
                animate={{ rotate: open === i ? 45 : 0 }}
                viewBox="0 0 24 24"
                fill="none"
                className="ml-4 h-4 w-4 shrink-0 text-lavender"
              >
                <path
                  d="M12 5v14M5 12h14"
                  stroke="currentColor"
                  strokeWidth="2.2"
                  strokeLinecap="round"
                />
              </motion.svg>
            </button>
            <AnimatePresence initial={false}>
              {open === i && (
                <motion.div
                  initial={{ height: 0, opacity: 0 }}
                  animate={{ height: "auto", opacity: 1 }}
                  exit={{ height: 0, opacity: 0 }}
                  transition={{ duration: 0.28, ease: "easeInOut" }}
                >
                  <p className="px-5 pb-5 text-sm leading-relaxed text-subtext0">
                    {f.a}
                  </p>
                </motion.div>
              )}
            </AnimatePresence>
          </motion.div>
        ))}
      </div>
    </section>
  );
}
