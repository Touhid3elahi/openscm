/**
 * Reporting module: read-only supplier performance and status summaries for the dashboard. Owns no tables and
 * publishes no events; every figure is read through the public *Query interfaces of purchasing, receiving, invoice
 * and edi (plus masterdata's public service for supplier names), never through their mappers (ADR-001).
 */
package com.openscm.reporting;
