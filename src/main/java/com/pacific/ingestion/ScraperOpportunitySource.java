package com.pacific.ingestion;

import com.pacific.opportunity.Opportunity;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Base class for any source that scrapes an HTML listing page.
 *
 * Subclasses provide:
 *   - the listing URL
 *   - a CSS selector that isolates each opportunity "card"
 *   - logic to map one card Element → Opportunity (parseCard)
 *
 * The base handles fetching the page (with a real User-Agent), iterating cards,
 * and swallowing per-card failures so one bad row doesn't kill the whole run.
 */
public abstract class ScraperOpportunitySource implements OpportunitySource {

    protected final Logger log = LoggerFactory.getLogger(getClass());
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; PacificBot/0.1; +https://pacific.app/bot)";

    protected abstract String listingUrl();

    /** CSS selector isolating each opportunity card on the page. */
    protected abstract String cardSelector();

    /** Map one card element to an Opportunity, or return null to skip it. */
    protected abstract Opportunity parseCard(Element card);

    @Override
    public List<Opportunity> fetch() throws Exception {
        List<Opportunity> out = new ArrayList<>();
        Document doc = Jsoup.connect(listingUrl())
                .userAgent(USER_AGENT)
                .timeout(20_000)
                .get();
        Elements cards = doc.select(cardSelector());
        for (Element card : cards) {
            try {
                Opportunity o = parseCard(card);
                if (o != null) {
                    o.setSourceId(sourceId());
                    o.setSourceName(sourceName());
                    out.add(o);
                }
            } catch (Exception e) {
                log.debug("Failed to parse a card in {}: {}", sourceId(), e.getMessage());
            }
        }
        log.info("Scraper source {} fetched {} cards", sourceId(), out.size());
        return out;
    }

    /** Helper: fetch a detail page for deeper extraction. */
    protected Document fetchDetail(String url) throws Exception {
        return Jsoup.connect(url).userAgent(USER_AGENT).timeout(20_000).get();
    }
}
