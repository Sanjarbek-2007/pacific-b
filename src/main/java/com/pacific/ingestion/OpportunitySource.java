package com.pacific.ingestion;

import com.pacific.opportunity.Opportunity;

import java.util.List;

/**
 * Pluggable source of opportunities. Every implementation declares its ID, name,
 * and how often it should be polled, then produces a list of normalised
 * Opportunity objects when fetch() is called.
 *
 * This is the abstraction that lets Pacific scale to hundreds of disparate
 * sources without ad-hoc per-source code in the core.
 *
 * Implement this for each of:
 *   - government portals (Uzbekistan IT Park, US grants.gov, EU funding portal)
 *   - scholarship sites (Chevening, DAAD, Fulbright)
 *   - job/program aggregators
 *   - RSS feeds
 *   - HTML-scraped pages
 *   - API integrations
 */
public interface OpportunitySource {

    /** Stable unique id (e.g. "uz.itpark.startupbase"). */
    String sourceId();

    /** Human-readable name. */
    String sourceName();

    /** Cron expression for how often this source should be polled. */
    default String cron() { return "0 0 */6 * * *"; }

    /** Whether this source runs automatically on schedule. False for manual-only. */
    default boolean scheduled() { return true; }

    /** Pull the latest opportunities. Implementations should be idempotent. */
    List<Opportunity> fetch() throws Exception;
}
