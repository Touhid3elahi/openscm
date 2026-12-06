import { labelResponse } from "@/lib/labelResponse";

export const dynamic = "force-dynamic";

/** Label of one package (first call prints, later calls reissue). */
export async function GET(_request: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return labelResponse("package", id);
}
