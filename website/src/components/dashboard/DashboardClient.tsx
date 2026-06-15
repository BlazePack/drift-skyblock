"use client";

import { useState } from "react";
import { signOut } from "next-auth/react";
import { BuyButton } from "@/components/AuthButtons";

export function CopyKey({ licenseKey }: { licenseKey: string }) {
  const [copied, setCopied] = useState(false);
  const [revealed, setRevealed] = useState(false);

  const masked =
    licenseKey.slice(0, 6) + "•••••-•••••-•••••-" + licenseKey.slice(-5);

  return (
    <div className="flex flex-wrap items-center gap-3">
      <code className="rounded-lg border border-white/10 bg-black/40 px-4 py-2.5 font-mono text-sm text-emerald-300">
        {revealed ? licenseKey : masked}
      </code>
      <button
        onClick={() => setRevealed((r) => !r)}
        className="rounded-lg border border-white/10 bg-white/5 px-3 py-2 text-xs font-semibold transition hover:bg-white/10"
      >
        {revealed ? "Hide" : "Reveal"}
      </button>
      <button
        onClick={async () => {
          await navigator.clipboard.writeText(licenseKey);
          setCopied(true);
          setTimeout(() => setCopied(false), 1500);
        }}
        className="rounded-lg border border-white/10 bg-white/5 px-3 py-2 text-xs font-semibold transition hover:bg-white/10"
      >
        {copied ? "Copied!" : "Copy"}
      </button>
    </div>
  );
}

export function ResetDeviceButton({ disabled }: { disabled: boolean }) {
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  const onClick = async () => {
    if (
      !confirm(
        "Reset your device binding? Your license will re-bind to the next PC that launches Drift. You can only do this once every 30 days."
      )
    )
      return;
    setBusy(true);
    setMessage(null);
    try {
      const res = await fetch("/api/license/reset-device", { method: "POST" });
      const data = await res.json();
      if (res.ok) {
        window.location.reload();
      } else {
        setMessage(data.error ?? "Could not reset device.");
      }
    } catch {
      setMessage("Could not reset device.");
    }
    setBusy(false);
  };

  return (
    <div>
      <button
        onClick={onClick}
        disabled={disabled || busy}
        className="rounded-lg border border-amber-400/30 bg-amber-400/10 px-4 py-2 text-xs font-semibold text-amber-300 transition hover:bg-amber-400/20 disabled:cursor-not-allowed disabled:opacity-50"
      >
        {busy ? "Resetting…" : "Reset device binding"}
      </button>
      {message && <p className="mt-2 text-xs text-amber-400">{message}</p>}
    </div>
  );
}

export function ManageBillingButton() {
  const [busy, setBusy] = useState(false);

  return (
    <button
      onClick={async () => {
        setBusy(true);
        try {
          const res = await fetch("/api/billing-portal", { method: "POST" });
          const data = await res.json();
          if (data.url) window.location.href = data.url;
          else setBusy(false);
        } catch {
          setBusy(false);
        }
      }}
      disabled={busy}
      className="rounded-lg border border-white/10 bg-white/5 px-4 py-2 text-sm font-semibold transition hover:bg-white/10 disabled:opacity-60"
    >
      {busy ? "Opening…" : "Manage billing"}
    </button>
  );
}

export function SubscribeButton({ signedIn }: { signedIn: boolean }) {
  return (
    <BuyButton
      signedIn={signedIn}
      className="rounded-lg bg-emerald-400 px-5 py-2.5 text-sm font-bold text-emerald-950 transition hover:bg-emerald-300 disabled:opacity-60"
    >
      Subscribe now
    </BuyButton>
  );
}

export function SignOutButton() {
  return (
    <button
      onClick={() => signOut({ callbackUrl: "/" })}
      className="text-sm text-zinc-500 transition hover:text-white"
    >
      Sign out
    </button>
  );
}
