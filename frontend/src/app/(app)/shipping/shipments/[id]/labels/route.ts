import { labelResponse } from "@/lib/labelResponse";

export const dynamic = "force-dynamic";

/** Labels of every package of the shipment, one 4x6 page each. */
export async function GET(_request: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return labelResponse("shipment", id);
}
