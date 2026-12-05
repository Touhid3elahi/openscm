# edi-engine
X12 EDI parse/generate service (Phase 3).

Outbound X12 850 (Purchase Order) generation is implemented in the backend `com.openscm.edi` module
(`backend/src/main/java/com/openscm/edi`): an approved PO produces one stored 850 in `edi_message`, served by
`GET /api/edi/messages` and `GET /api/edi/messages/{id}/raw`. This directory is reserved for the standalone
parse/generate service (810/856 and inbound parsing) and is not started yet.
