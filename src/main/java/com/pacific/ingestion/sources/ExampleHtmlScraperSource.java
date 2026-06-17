package com.pacific.ingestion.sources;

import com.pacific.ingestion.ScraperOpportunitySource;
import com.pacific.opportunity.Opportunity;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * EXAMPLE scraper template. Disabled by default. Point
 * pacific.sources.example-scraper.url at a real listing page and adjust the
 * selectors below to match its HTML.
 */
@Component
public class ExampleHtmlScraperSource extends ScraperOpportunitySource {

    @Value("${pacific.sources.example-scraper.url:}")
    private String url;

    @Override public String sourceId() { return "example.grants.scraper"; }
    @Override public String sourceName() { return "Example Grants (Scraper)"; }
    @Override protected String listingUrl() { return url; }
    @Override protected String cardSelector() { return "article.opportunity, .grant-card, .listing-item"; }

    @Override public boolean scheduled() { return url != null && !url.isBlank(); }

    @Override
    protected Opportunity parseCard(Element card) {
        String title = text(card, "h2, h3, .title");
        if (title.isBlank()) return null;
        Opportunity o = new Opportunity();
        o.setType("grant");
        o.setTitle(title);
        o.setDescription(text(card, "p, .description, .summary"));
        Element link = card.selectFirst("a[href]");
        if (link != null) o.setUrl(link.absUrl("href"));
        return o;
    }

    private String text(Element root, String selector) {
        Element el = root.selectFirst(selector);
        return el == null ? "" : el.text().trim();
    }
}
