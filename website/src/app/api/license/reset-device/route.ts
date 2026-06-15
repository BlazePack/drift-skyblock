import { NextResponse } from "next/server";
import { auth } from "@/auth";
import { prisma } from "@/lib/prisma";
import { DEVICE_RESET_COOLDOWN_MS } from "@/lib/license";

export async function POST() {
  const session = await auth();
  if (!session?.user?.id) {
    return NextResponse.json({ error: "Not signed in" }, { status: 401 });
  }

  const license = await prisma.license.findUnique({
    where: { userId: session.user.id },
  });
  if (!license) {
    return NextResponse.json({ error: "No license" }, { status: 404 });
  }
  if (!license.hwid) {
    return NextResponse.json({ error: "No device bound" }, { status: 400 });
  }

  if (
    license.lastDeviceResetAt &&
    license.lastDeviceResetAt.getTime() + DEVICE_RESET_COOLDOWN_MS > Date.now()
  ) {
    const nextReset = new Date(
      license.lastDeviceResetAt.getTime() + DEVICE_RESET_COOLDOWN_MS
    );
    return NextResponse.json(
      {
        error: `Device can only be reset once every 30 days. Next reset: ${nextReset.toISOString().slice(0, 10)}`,
      },
      { status: 429 }
    );
  }

  await prisma.license.update({
    where: { id: license.id },
    data: {
      hwid: null,
      mcUuid: null,
      hwidBoundAt: null,
      lastDeviceResetAt: new Date(),
    },
  });

  return NextResponse.json({ ok: true });
}
