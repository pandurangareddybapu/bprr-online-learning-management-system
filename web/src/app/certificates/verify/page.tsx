"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button, Card, Field, Input } from "@/components/ui";

export default function VerifyPage() {
  const router = useRouter();
  const [serial, setSerial] = useState("");
  return (
    <div className="mx-auto max-w-md px-4 py-16">
      <Card className="p-6">
        <h1 className="text-xl font-bold">Verify a certificate</h1>
        <form className="mt-4 space-y-3" onSubmit={(e) => { e.preventDefault(); router.push(`/certificates/${encodeURIComponent(serial.trim().toUpperCase())}`); }}>
          <Field label="Certificate ID" htmlFor="serial"><Input id="serial" required placeholder="LMS-XXXX-XXXX-XXXX" value={serial} onChange={(e) => setSerial(e.target.value)} /></Field>
          <Button>Verify</Button>
        </form>
      </Card>
    </div>
  );
}
