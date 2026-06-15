import { NextResponse } from "next/server";
import { prisma } from "@/lib/prisma";
import { rateLimit } from "@/lib/rate-limit";
import {
  CHECK_INTERVAL_SECONDS,
  EXPIRY_GRACE_MS,
  licensePayloadToSign,
  signLicensePayload,
} from "@/lib/license";

type ValidateBody = {
  key?: string;
  hwid?: string;
  mcUuid?: string;
  nonce?: string;
};

function signedResponse(args: {
  licenseKey: string;
  hwid: string;
  valid: boolean;
  reason: string;
  expiresAt: number;
  clientNonce: string;
  status?: number;
}) {
  const timestamp = Math.floor(Date.now() / 1000);
  const payload = licensePayloadToSign({
    licenseKey: args.licenseKey,
    hwid: args.hwid,
    valid: args.valid,
    reason: args.reason,
    expiresAt: args.expiresAt,
    checkIntervalSeconds: CHECK_INTERVAL_SECONDS,
    timestamp,
    clientNonce: args.clientNonce,
  });
  return NextResponse.json(
    {
      valid: args.valid,
      reason: args.reason,
      expiresAt: args.expiresAt,
      checkIntervalSeconds: CHECK_INTERVAL_SECONDS,
      timestamp,
      nonce: args.clientNonce,
      signature: signLicensePayload(payload),
    },
    { status: args.status ?? 200 }
  );
}

export async function POST(req: Request) {
  const ip =
    req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ?? "unknown";

  const ipLimit = rateLimit(`lv:ip:${ip}`, 60, 60_000);
  if (!ipLimit.allowed) {
    return NextResponse.json(
      { error: "Too many requests" },
      {
        status: 429,
        headers: { "Retry-After": String(ipLimit.retryAfterSeconds) },
      }
    );
  }

  let body: ValidateBody;
  try {
    body = await req.json();
  } catch {
    return NextResponse.json({ error: "Invalid body" }, { status: 400 });
  }

  const key = (body.key ?? "").trim().toUpperCase();
  const hwid = (body.hwid ?? "").trim();
  const mcUuid = (body.mcUuid ?? "").trim() || null;
  const nonce = (body.nonce ?? "").trim().slice(0, 64);

  if (!key || !hwid || !nonce) {
    return NextResponse.json(
      { error: "key, hwid and nonce are required" },
      { status: 400 }
    );
  }

  const keyLimit = rateLimit(`lv:key:${key}`, 20, 60_000);
  if (!keyLimit.allowed) {
    return NextResponse.json(
      { error: "Too many requests" },
      {
        status: 429,
        headers: { "Retry-After": String(keyLimit.retryAfterSeconds) },
      }
    );
  }

  const license = await prisma.license.findUnique({ where: { key } });

  const respond = async (valid: boolean, reason: string) => {
    if (license) {
      await prisma.licenseCheck.create({
        data: {
          licenseId: license.id,
          hwid,
          mcUuid,
          ip,
          result: reason || "ok",
        },
      });
    }
    return signedResponse({
      licenseKey: key,
      hwid,
      valid,
      reason: reason || "ok",
      expiresAt: license?.currentPeriodEnd
        ? Math.floor(license.currentPeriodEnd.getTime() / 1000)
        : 0,
      clientNonce: nonce,
    });
  };

  if (!license) {
    return signedResponse({
      licenseKey: key,
      hwid,
      valid: false,
      reason: "not_found",
      expiresAt: 0,
      clientNonce: nonce,
    });
  }

  if (license.status === "SUSPENDED") {
    return respond(false, "suspended");
  }
  if (license.status !== "ACTIVE") {
    return respond(false, "subscription_inactive");
  }
  if (
    license.currentPeriodEnd &&
    license.currentPeriodEnd.getTime() + EXPIRY_GRACE_MS < Date.now()
  ) {
    return respond(false, "expired");
  }

  // Device binding: first valid check locks the license to this machine.
  if (!license.hwid) {
    await prisma.license.update({
      where: { id: license.id },
      data: {
        hwid,
        mcUuid,
        hwidBoundAt: new Date(),
        lastSeenAt: new Date(),
        lastSeenHwid: hwid,
      },
    });
    return respond(true, "ok_bound");
  }

  if (license.hwid !== hwid) {
    // Someone else (or another machine) is using this key — flag it.
    await prisma.license.update({
      where: { id: license.id },
      data: {
        flaggedAt: new Date(),
        flagReason: `hwid_mismatch from ${ip}`,
      },
    });
    return respond(false, "hwid_mismatch");
  }

  await prisma.license.update({
    where: { id: license.id },
    data: { lastSeenAt: new Date(), lastSeenHwid: hwid, mcUuid },
  });
  return respond(true, "ok");
}
