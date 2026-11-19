import Link from "next/link";

export default function Footer() {
  return (
    <footer className="border-t border-lavender/10">
      <div className="mx-auto flex max-w-6xl flex-col items-center justify-between gap-4 px-6 py-10 text-sm text-subtext0 md:flex-row">
        <p>
          <span className="font-semibold text-text">
            Drift<span className="text-lavender">.</span>
          </span>{" "}
          — © {new Date().getFullYear()}
        </p>
        <div className="flex items-center gap-6">
          <Link href="/#features" className="transition hover:text-lavender">
            Features
          </Link>
          <Link href="/#pricing" className="transition hover:text-lavender">
            Pricing
          </Link>
          <Link href="/#faq" className="transition hover:text-lavender">
            FAQ
          </Link>
        </div>
        <p className="font-mono text-xs text-overlay0">
          Not affiliated with Hypixel or Mojang.
        </p>
      </div>
    </footer>
  );
}
