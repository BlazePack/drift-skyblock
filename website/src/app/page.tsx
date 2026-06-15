import { auth } from "@/auth";
import { formatPrice, getMonthlyPrice } from "@/lib/stripe";
import Navbar from "@/components/landing/Navbar";
import Hero from "@/components/landing/Hero";
import Stats from "@/components/landing/Stats";
import Features from "@/components/landing/Features";
import HowItWorks from "@/components/landing/HowItWorks";
import Pricing from "@/components/landing/Pricing";
import FAQ from "@/components/landing/FAQ";
import Footer from "@/components/landing/Footer";

export const dynamic = "force-dynamic";

export default async function Home() {
  const [session, price] = await Promise.all([auth(), getMonthlyPrice()]);
  const priceLabel = formatPrice(price);

  return (
    <main className="flex-1">
      <Navbar />
      <Hero priceLabel={priceLabel} />
      <Stats />
      <Features />
      <HowItWorks />
      <Pricing
        priceLabel={priceLabel}
        interval={price.interval}
        signedIn={!!session?.user}
      />
      <FAQ />
      <Footer />
    </main>
  );
}
