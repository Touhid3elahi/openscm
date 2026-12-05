/**
 * Shared events module: cross-module domain event contracts that would otherwise force a
 * dependency cycle between producing and consuming modules (see ADR-001). Contains only
 * immutable event records, no behaviour.
 */
package com.openscm.events;
