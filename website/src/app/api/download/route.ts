import { NextResponse } from "next/server";
import { readFile } from "node:fs/promises";
import path from "node:path";
import { auth } from "@/auth";
import { prisma } from "@/lib/prisma";

export async function GET() {
  const session = await auth();
  if (!session?.user?.id) {
    return NextResponse.json({ error: "Not signed in" }, { status: 401 });
  }

  const license = await prisma.license.findUnique({
    where: { userId: session.user.id },
  });
  if (!license || license.status !== "ACTIVE") {
    return NextResponse.json(
      { error: "An active subscription is required to download Drift" },
      { status: 403 }
    );
  }

  const jarPath = path.resolve(
    /* turbopackIgnore: true */ process.cwd(),
    process.env.DRIFT_JAR_PATH ?? "private/drift.jar"
  );

  let file: Buffer;
  try {
    file = await readFile(jarPath);
  } catch {
    return NextResponse.json(
      { error: "Download is not available yet. Check back soon." },
      { status: 503 }
    );
  }

  return new NextResponse(new Uint8Array(file), {
    headers: {
      "Content-Type": "application/java-archive",
      "Content-Disposition": 'attachment; filename="drift.jar"',
      "Cache-Control": "no-store",
    },
  });
}
