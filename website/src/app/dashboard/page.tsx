import Link from "next/link";
import { redirect } from "next/navigation";
import { auth } from "@/auth";
import { prisma } from "@/lib/prisma";
import { ensureLicense } from "@/lib/license";
import Navbar from "@/components/landing/Navbar";
import Footer from "@/components/landing/Footer";
import {
  CopyKey,
  ManageBillingButton,
  ResetDeviceButton,
  SignOutButton,
  SubscribeButton,
} from "@/components/dashboard/DashboardClient";

export const dynamic = "force-dynamic";

function StatusPill({ status }: { status: string }) {
  const styles: Record<string, string> = {
    ACTIVE: "bg-mocha-green/15 text-mocha-green border-mocha-green/30",
    INACTIVE: "bg-surface0/60 text-subtext0 border-lavender/15",
    SUSPENDED: "bg-red-400/15 text-red-300 border-red-400/30",
  };
  const labels: Record<string, string> = {
    ACTIVE: "Active",
    INACTIVE: "No active subscription",
    SUSPENDED: "Suspended",
  };
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-[5px] border px-3 py-1 text-xs font-semibold ${styles[status] ?? styles.INACTIVE}`}
    >
      <span className="h-1.5 w-1.5 rounded-full bg-current" />
      {labels[status] ?? status}
    </span>
  );
}

function Card({
  title,
  children,
}: {
  title: string;
  children: React.ReactNode;
}) {
  return (
    <section className="panel p-6 backdrop-blur">
      <h2 className="mb-4 text-xs font-semibold uppercase tracking-widest text-subtext0">
        {title}
      </h2>
      {children}
    </section>
  );
}

export default async function DashboardPage() {
  const session = await auth();
  if (!session?.user?.id) redirect("/");

  const user = await prisma.user.findUnique({
    where: { id: session.user.id },
  });
  if (!user) redirect("/");

  const license = await ensureLicense(user.id);
  const isActive = license.status === "ACTIVE";

  return (
    <main className="flex-1">
      <Navbar />

      <div className="mx-auto max-w-4xl px-6 pb-24 pt-28">
        <div className="mb-10 flex items-center justify-between">
          <div className="flex items-center gap-4">
            {user.image && (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={user.image}
                alt=""
                className="h-14 w-14 rounded-full border border-lavender/20"
              />
            )}
            <div>
              <h1 className="text-2xl font-semibold tracking-tight text-text">
                {user.name ?? "Pilot"}
              </h1>
              <p className="text-sm text-subtext0">
                Discord linked · ID {user.discordId ?? "—"}
              </p>
            </div>
          </div>
          <SignOutButton />
        </div>

        <div className="grid gap-4">
          <Card title="Subscription">
            <div className="flex flex-wrap items-center justify-between gap-4">
              <div>
                <StatusPill status={license.status} />
                {isActive && license.currentPeriodEnd && (
                  <p className="mt-3 text-sm text-subtext0">
                    Renews{" "}
                    <span className="font-semibold text-text">
                      {license.currentPeriodEnd.toLocaleDateString("en-US", {
                        month: "long",
                        day: "numeric",
                        year: "numeric",
                      })}
                    </span>
                  </p>
                )}
                {!isActive && (
                  <p className="mt-3 text-sm text-subtext0">
                    Subscribe to unlock the download and activate your license.
                  </p>
                )}
              </div>
              <div className="flex items-center gap-3">
                {user.stripeCustomerId && <ManageBillingButton />}
                {!isActive && <SubscribeButton signedIn />}
              </div>
            </div>
          </Card>

          <Card title="Download">
            {isActive ? (
              <div className="flex flex-wrap items-center justify-between gap-4">
                <p className="text-sm text-subtext0">
                  Drop the JAR into your Fabric{" "}
                  <code className="rounded-[4px] bg-crust/60 px-1.5 py-0.5 font-mono text-xs text-lavender">
                    mods
                  </code>{" "}
                  folder, then add your license key to{" "}
                  <code className="rounded-[4px] bg-crust/60 px-1.5 py-0.5 font-mono text-xs text-lavender">
                    config/drift/config.json
                  </code>
                  .
                </p>
                <a
                  href="/api/download"
                  className="rounded-[5px] bg-lavender px-5 py-2.5 text-sm font-semibold text-crust transition hover:bg-mauve"
                >
                  Download Drift
                </a>
              </div>
            ) : (
              <p className="text-sm text-overlay0">
                The download unlocks with an active subscription.
              </p>
            )}
          </Card>

          <Card title="License key">
            <CopyKey licenseKey={license.key} />
            <p className="mt-3 text-xs text-overlay0">
              Personal and device-bound on first launch. Never share it.
            </p>
          </Card>

          <Card title="Device">
            {license.hwid ? (
              <div className="flex flex-wrap items-center justify-between gap-4">
                <div>
                  <p className="text-sm text-subtext1">
                    Bound to device{" "}
                    <code className="rounded-[4px] bg-crust/60 px-1.5 py-0.5 font-mono text-xs text-lavender">
                      {license.hwid.slice(0, 12)}…
                    </code>
                  </p>
                  <p className="mt-1 text-xs text-overlay0">
                    {license.hwidBoundAt &&
                      `Since ${license.hwidBoundAt.toLocaleDateString()}`}
                    {license.lastSeenAt &&
                      ` · last check-in ${license.lastSeenAt.toLocaleString()}`}
                  </p>
                </div>
                <ResetDeviceButton disabled={false} />
              </div>
            ) : (
              <p className="text-sm text-overlay0">
                No device bound yet — locks to the first PC that launches Drift
                with your key.
              </p>
            )}
          </Card>
        </div>

        <p className="mt-10 text-center text-sm text-overlay0">
          Need help? Join the Discord or head{" "}
          <Link href="/" className="text-lavender hover:underline">
            home
          </Link>
          .
        </p>
      </div>

      <Footer />
    </main>
  );
}
