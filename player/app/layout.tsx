import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Streams player",
  description: "Plays encoded movies from the streaming service by movie id.",
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
