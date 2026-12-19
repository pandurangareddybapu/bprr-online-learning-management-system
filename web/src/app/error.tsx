"use client";

export default function GlobalError({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <div className="mx-auto max-w-xl px-4 py-24 text-center" role="alert">
      <h1 className="text-2xl font-bold">Something went wrong</h1>
      <p className="mt-2 text-slate-600">{error.digest ? `Reference: ${error.digest}` : "Please try again."}</p>
      <button onClick={reset} className="mt-6 rounded-lg bg-brand-600 px-4 py-2 text-white">Try again</button>
    </div>
  );
}
