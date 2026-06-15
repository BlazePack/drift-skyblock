import Link from "next/link";

export default function Footer() {
  return (
    <footer className="border-t border-white/5">
      <div className="mx-auto flex max-w-6xl flex-col items-center justify-between gap-4 px-6 py-10 text-sm text-zinc-500 md:flex-row">
        <p>
          <span className="font-bold text-zinc-300">
            DRIFT<span className="text-emerald-400">.</span>
          </span>{" "}
          — © {new Date().getFullYear()}
        </p>
        <div className="flex items-center gap-6">
          <Link href="/#features" className="transition hover:text-white">
            Features
          </Link>
          <Link href="/#pricing" className="transition hover:text-white">
            Pricing
          </Link>
          <Link href="/#faq" className="transition hover:text-white">
            FAQ
          </Link>
        </div>
        <p className="font-mono text-xs text-zinc-600">
          Not affiliated with Hypixel or Mojang.
        </p>
      </div>
    </footer>
  );
}
