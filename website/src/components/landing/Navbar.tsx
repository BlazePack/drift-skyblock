import Link from "next/link";
import { auth } from "@/auth";
import { SignInButton } from "@/components/AuthButtons";

export default async function Navbar() {
  const session = await auth();

  return (
    <header className="fixed inset-x-0 top-0 z-50 border-b border-lavender/10 bg-crust/75 backdrop-blur-xl">
      <nav className="mx-auto flex h-16 max-w-6xl items-center justify-between px-6">
        <Link href="/" className="flex items-center gap-2.5">
          <span className="flex h-7 w-7 items-center justify-center rounded-[5px] border border-lavender/20 bg-mantle text-lavender">
            <svg viewBox="0 0 24 24" fill="none" className="h-4 w-4">
              <path
                d="M3 17c4-1 6-4 7-8m0 0c3 6 7 7 11 5M10 9c-2-2-5-3-7-2"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
              />
            </svg>
          </span>
          <span className="text-lg font-semibold tracking-tight text-text">
            Drift<span className="text-lavender">.</span>
          </span>
        </Link>

        <div className="hidden items-center gap-8 text-sm text-subtext0 md:flex">
          <Link href="/#features" className="transition hover:text-lavender">
            Features
          </Link>
          <Link href="/#how-it-works" className="transition hover:text-lavender">
            How it works
          </Link>
          <Link href="/#pricing" className="transition hover:text-lavender">
            Pricing
          </Link>
          <Link href="/#faq" className="transition hover:text-lavender">
            FAQ
          </Link>
        </div>

        <div className="flex items-center gap-3">
          {session?.user ? (
            <Link
              href="/dashboard"
              className="inline-flex items-center gap-2 rounded-[5px] border border-lavender/20 bg-mantle px-4 py-2 text-sm font-semibold text-text transition hover:border-lavender/40 hover:bg-surface0/40"
            >
              {session.user.image && (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={session.user.image}
                  alt=""
                  className="h-5 w-5 rounded-full"
                />
              )}
              Dashboard
            </Link>
          ) : (
            <SignInButton />
          )}
        </div>
      </nav>
    </header>
  );
}
