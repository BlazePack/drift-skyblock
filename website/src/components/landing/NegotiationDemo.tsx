"use client";

import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";

type Msg = {
  from: "them" | "drift" | "system";
  text: string;
};

const SCRIPT: Msg[] = [
  { from: "system", text: "Guest joined · reading trade…" },
  { from: "system", text: "Hyperion ✦ Withered V · priced in 0.4s" },
  { from: "drift", text: "Offer" },
  { from: "them", text: "1.1b" },
  { from: "drift", text: "870m" },
  { from: "them", text: "1b" },
  { from: "drift", text: "935m max" },
  { from: "them", text: "Deal" },
  { from: "system", text: "Verified · bought 935m · resale ~1.18b" },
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
    <div className="panel relative w-full max-w-md p-5 backdrop-blur">
      <div className="mb-4 flex items-center justify-between">
        <div className="flex items-center gap-2">
          <span className="relative flex h-2.5 w-2.5">
            <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-lavender opacity-50" />
            <span className="relative inline-flex h-2.5 w-2.5 rounded-full bg-lavender" />
          </span>
          <span className="text-xs font-semibold uppercase tracking-widest text-lavender">
            Live negotiation
          </span>
        </div>
        <span className="font-mono text-xs text-overlay0">autopilot on</span>
      </div>

      <div className="flex min-h-[300px] flex-col justify-end gap-2">
        <AnimatePresence initial={false}>
          {visible.map((msg, i) => (
            <motion.div
              key={`${i}-${msg.text}`}
              initial={{ opacity: 0, y: 12, scale: 0.98 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.28, ease: "easeOut" }}
              className={
                msg.from === "system"
                  ? "self-center rounded-full border border-lavender/10 bg-surface0/40 px-3 py-1 text-center font-mono text-[11px] text-subtext0"
                  : msg.from === "drift"
                    ? "max-w-[80%] self-end rounded-[5px] rounded-br-sm bg-lavender/15 px-3.5 py-2 text-sm text-text"
                    : "max-w-[80%] self-start rounded-[5px] rounded-bl-sm bg-surface0/50 px-3.5 py-2 text-sm text-subtext1"
              }
            >
              {msg.from !== "system" && (
                <span
                  className={
                    "mb-0.5 block text-[10px] font-bold uppercase tracking-wider " +
                    (msg.from === "drift" ? "text-lavender" : "text-overlay0")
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
