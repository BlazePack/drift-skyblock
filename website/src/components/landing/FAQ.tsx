"use client";

import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";

const FAQS = [
  {
    q: "How do I get the mod after subscribing?",
    a: "Sign in with Discord, subscribe, and the download unlocks instantly in your dashboard along with your personal license key. Drop the JAR in your Fabric mods folder, paste the key in once, and you're live.",
  },
  {
    q: "Can I share the mod or my key with a friend?",
    a: "No — and it won't work if you try. Your license is bound to your Discord account and to the first PC it runs on. The mod checks in with our servers regularly, so a copied JAR or shared key simply refuses to run anywhere else.",
  },
  {
    q: "What if I get a new PC?",
    a: "You can reset your device binding from the dashboard once every 30 days. Your license instantly re-binds to the new machine on its next launch.",
  },
  {
    q: "How do payments work?",
    a: "Payments are processed by Stripe — the same processor used by Amazon and Shopify. We never see or store your card details. Crypto (USDC) is supported where available, and you can cancel anytime from your dashboard.",
  },
  {
    q: "What happens if I cancel?",
    a: "You keep full access until the end of the period you've already paid for. After that the mod deactivates itself — resubscribe at any time and everything picks up where you left off.",
  },
  {
    q: "Does Drift reveal how its pricing works?",
    a: "The short version: it reads every attribute on an item and checks it against a massive amount of live and historical market data in under half a second. The long version is our secret sauce — that's why it wins.",
  },
];

export default function FAQ() {
  const [open, setOpen] = useState<number | null>(0);

  return (
    <section id="faq" className="mx-auto max-w-3xl px-6 py-24 md:py-32">
      <motion.div
        initial={{ opacity: 0, y: 20 }}
        whileInView={{ opacity: 1, y: 0 }}
        viewport={{ once: true, margin: "-80px" }}
        transition={{ duration: 0.6 }}
        className="mb-12 text-center"
      >
        <p className="mb-3 text-xs font-bold uppercase tracking-[0.25em] text-emerald-400">
          FAQ
        </p>
        <h2 className="text-3xl font-extrabold tracking-tight md:text-4xl">
          Questions, answered.
        </h2>
      </motion.div>

      <div className="space-y-3">
        {FAQS.map((f, i) => (
          <motion.div
            key={f.q}
            initial={{ opacity: 0, y: 14 }}
            whileInView={{ opacity: 1, y: 0 }}
            viewport={{ once: true, margin: "-30px" }}
            transition={{ delay: i * 0.05, duration: 0.45 }}
            className="overflow-hidden rounded-xl border border-white/5 bg-zinc-900/50"
          >
            <button
              onClick={() => setOpen(open === i ? null : i)}
              className="flex w-full items-center justify-between px-5 py-4 text-left text-sm font-semibold transition hover:bg-white/5"
            >
              {f.q}
              <motion.svg
                animate={{ rotate: open === i ? 45 : 0 }}
                viewBox="0 0 24 24"
                fill="none"
                className="ml-4 h-4 w-4 shrink-0 text-emerald-400"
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
                  transition={{ duration: 0.3, ease: "easeInOut" }}
                >
                  <p className="px-5 pb-5 text-sm leading-relaxed text-zinc-400">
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
