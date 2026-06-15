// Generates the Ed25519 keypair used to sign license validation responses.
// Run with: npm run license:keygen
import { generateKeyPairSync } from "node:crypto";

const { publicKey, privateKey } = generateKeyPairSync("ed25519");

const privDer = privateKey.export({ format: "der", type: "pkcs8" });
const pubDer = publicKey.export({ format: "der", type: "spki" });

console.log("Add to website/.env:\n");
console.log(`LICENSE_SIGNING_PRIVATE_KEY=${privDer.toString("base64")}`);
console.log(`LICENSE_SIGNING_PUBLIC_KEY=${pubDer.toString("base64")}`);
console.log(
  "\nPut the PUBLIC key into the mod config (config/drift/config.json -> license.serverPublicKey)."
);
