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
      <code className="rounded-[5px] border border-lavender/20 bg-crust/60 px-4 py-2.5 font-mono text-sm text-lavender">
        {revealed ? licenseKey : masked}
      </code>
      <button
        onClick={() => setRevealed((r) => !r)}
        className="rounded-[5px] border border-lavender/15 bg-mantle px-3 py-2 text-xs font-semibold text-subtext1 transition hover:border-lavender/35 hover:text-text"
      >
        {revealed ? "Hide" : "Reveal"}
      </button>
      <button
        onClick={async () => {
          await navigator.clipboard.writeText(licenseKey);
          setCopied(true);
          setTimeout(() => setCopied(false), 1500);
        }}
        className="rounded-[5px] border border-lavender/15 bg-mantle px-3 py-2 text-xs font-semibold text-subtext1 transition hover:border-lavender/35 hover:text-text"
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
        className="rounded-[5px] border border-peach/30 bg-peach/10 px-4 py-2 text-xs font-semibold text-peach transition hover:bg-peach/20 disabled:cursor-not-allowed disabled:opacity-50"
      >
        {busy ? "Resetting…" : "Reset device binding"}
      </button>
      {message && <p className="mt-2 text-xs text-peach">{message}</p>}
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
      className="rounded-[5px] border border-lavender/15 bg-mantle px-4 py-2 text-sm font-semibold text-subtext1 transition hover:border-lavender/35 hover:text-text disabled:opacity-60"
    >
      {busy ? "Opening…" : "Manage billing"}
    </button>
  );
}

export function SubscribeButton({ signedIn }: { signedIn: boolean }) {
  return (
    <BuyButton
      signedIn={signedIn}
      className="rounded-[5px] bg-lavender px-5 py-2.5 text-sm font-semibold text-crust transition hover:bg-mauve disabled:opacity-60"
    >
      Subscribe now
    </BuyButton>
  );
}

export function SignOutButton() {
  return (
    <button
      onClick={() => signOut({ callbackUrl: "/" })}
      className="text-sm text-overlay0 transition hover:text-lavender"
    >
      Sign out
    </button>
  );
}
