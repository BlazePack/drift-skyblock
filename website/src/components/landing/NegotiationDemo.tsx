"use client";

import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";

type Msg = {
  from: "them" | "drift" | "system";
  text: string;
};

const SCRIPT: Msg[] = [
  { from: "system", text: "Guest joined your island · reading trade…" },
  { from: "system", text: "Hyperion ✦ Withered V · appraised in 0.4s" },
  { from: "drift", text: "Offer" },
  { from: "them", text: "1.1b" },
  { from: "drift", text: "870m" },
  { from: "them", text: "1b" },
  { from: "drift", text: "935m max" },
  { from: "them", text: "Deal" },
  { from: "system", text: "Trade verified · bought for 935m · est. resale 1.18b" },
];

export default function NegotiationDemo() {
  const [count, setCount] = useState(1);

  useEffect(() => {
    const id = setInterval(() => {
      setCount((c) => (c >= SCRIPT.length ? 1 : c + 1));
    }, 1700);
    return () => clearInterval(id);
  }, []);

  const visible = SCRIPT.slice(0, count);

  return (
    <div className="card-glow relative w-full max-w-md rounded-2xl bg-zinc-900/80 p-5 shadow-2xl shadow-emerald-500/10 backdrop-blur">
      <div className="mb-4 flex items-center justify-between">
        <div className="flex items-center gap-2">
          <span className="relative flex h-2.5 w-2.5">
            <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-60" />
            <span className="relative inline-flex h-2.5 w-2.5 rounded-full bg-emerald-400" />
          </span>
          <span className="text-xs font-semibold uppercase tracking-widest text-emerald-300">
            Live negotiation
          </span>
        </div>
        <span className="font-mono text-xs text-zinc-500">autopilot on</span>
      </div>

      <div className="flex min-h-[300px] flex-col justify-end gap-2">
        <AnimatePresence initial={false}>
          {visible.map((msg, i) => (
            <motion.div
              key={`${i}-${msg.text}`}
              initial={{ opacity: 0, y: 14, scale: 0.97 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.3, ease: "easeOut" }}
              className={
                msg.from === "system"
                  ? "self-center rounded-full border border-white/5 bg-white/5 px-3 py-1 text-center font-mono text-[11px] text-zinc-400"
                  : msg.from === "drift"
                    ? "max-w-[80%] self-end rounded-2xl rounded-br-sm bg-emerald-500/15 px-3.5 py-2 text-sm text-emerald-100"
                    : "max-w-[80%] self-start rounded-2xl rounded-bl-sm bg-white/8 px-3.5 py-2 text-sm text-zinc-200"
              }
            >
              {msg.from !== "system" && (
                <span
                  className={
                    "mb-0.5 block text-[10px] font-bold uppercase tracking-wider " +
                    (msg.from === "drift" ? "text-emerald-400" : "text-zinc-500")
                  }
                >
                  {msg.from === "drift" ? "Drift" : "Visitor"}
                </span>
              )}
              {msg.text}
            </motion.div>
          ))}
        </AnimatePresence>
      </div>
    </div>
  );
}
