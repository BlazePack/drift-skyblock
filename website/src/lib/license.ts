import { createPrivateKey, randomBytes, sign as edSign } from "node:crypto";
import { prisma } from "@/lib/prisma";

// Unambiguous alphabet (no 0/O, 1/I/L) for license keys.
const KEY_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

export function generateLicenseKey(): string {
  const groups: string[] = [];
  for (let g = 0; g < 4; g++) {
    const bytes = randomBytes(5);
    let group = "";
    for (let i = 0; i < 5; i++) {
      group += KEY_ALPHABET[bytes[i] % KEY_ALPHABET.length];
    }
    groups.push(group);
  }
  return `DRIFT-${groups.join("-")}`;
}

/**
 * License validation responses are signed with an Ed25519 private key held
 * only on the server. The mod ships the matching public key, so a cracked
 * "fake license server" cannot forge a valid response.
 */
export function signLicensePayload(payload: string): string {
  const keyB64 = process.env.LICENSE_SIGNING_PRIVATE_KEY;
  if (!keyB64) return "";
  const key = createPrivateKey({
    key: Buffer.from(keyB64, "base64"),
    format: "der",
    type: "pkcs8",
  });
  return edSign(null, Buffer.from(payload, "utf8"), key).toString("base64");
}

/**
 * Canonical string the server signs and the mod verifies. Field order must
 * match LicenseClient in the mod exactly.
 */
export function licensePayloadToSign(fields: {
  licenseKey: string;
  hwid: string;
  valid: boolean;
  reason: string;
  expiresAt: number; // epoch seconds, 0 if none
  checkIntervalSeconds: number;
  timestamp: number; // epoch seconds
  clientNonce: string;
}): string {
  return [
    fields.licenseKey,
    fields.hwid,
    fields.valid ? "1" : "0",
    fields.reason,
    String(fields.expiresAt),
    String(fields.checkIntervalSeconds),
    String(fields.timestamp),
    fields.clientNonce,
  ].join("|");
}

/** How often the mod should phone home (server-controlled). */
export const CHECK_INTERVAL_SECONDS = 30 * 60;

/** How long past the paid period a license keeps working (billing retries etc). */
export const EXPIRY_GRACE_MS = 24 * 60 * 60 * 1000;

/** Device binding can be reset by the user at most once per this window. */
export const DEVICE_RESET_COOLDOWN_MS = 30 * 24 * 60 * 60 * 1000;

/** Ensure the user has a license row, creating an inactive one if needed. */
export async function ensureLicense(userId: string) {
  const existing = await prisma.license.findUnique({ where: { userId } });
  if (existing) return existing;
  return prisma.license.create({
    data: { userId, key: generateLicenseKey() },
  });
}

export async function activateLicense(
  userId: string,
  stripeSubscriptionId: string,
  currentPeriodEnd: Date | null
) {
  const license = await ensureLicense(userId);
  return prisma.license.update({
    where: { id: license.id },
    data: {
      status: "ACTIVE",
      stripeSubscriptionId,
      currentPeriodEnd,
      flaggedAt: null,
      flagReason: null,
    },
  });
}

export async function deactivateLicenseBySubscription(
  stripeSubscriptionId: string
) {
  await prisma.license.updateMany({
    where: { stripeSubscriptionId },
    data: { status: "INACTIVE" },
  });
}
