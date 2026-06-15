import Stripe from "stripe";

// Placeholder keeps module evaluation from throwing when env isn't set
// (e.g. during build); every route guards on the real env vars before use.
export const stripe = new Stripe(
  process.env.STRIPE_SECRET_KEY || "sk_test_placeholder"
);

export type DisplayPrice = {
  amount: string;
  currency: string;
  interval: string;
};

const FALLBACK_PRICE: DisplayPrice = {
  amount: "9.99",
  currency: "usd",
  interval: "month",
};

/**
 * The monthly price is owned entirely by Stripe: change it in the Stripe
 * dashboard (or point STRIPE_PRICE_ID at a different Price) and the site
 * updates without a code change.
 */
export async function getMonthlyPrice(): Promise<DisplayPrice> {
  const priceId = process.env.STRIPE_PRICE_ID;
  if (!priceId || !process.env.STRIPE_SECRET_KEY) return FALLBACK_PRICE;
  try {
    const price = await stripe.prices.retrieve(priceId);
    if (price.unit_amount == null) return FALLBACK_PRICE;
    return {
      amount: (price.unit_amount / 100).toFixed(2),
      currency: price.currency,
      interval: price.recurring?.interval ?? "month",
    };
  } catch {
    return FALLBACK_PRICE;
  }
}

export function formatPrice(p: DisplayPrice): string {
  const symbol = p.currency === "usd" ? "$" : p.currency.toUpperCase() + " ";
  return `${symbol}${p.amount}`;
}
