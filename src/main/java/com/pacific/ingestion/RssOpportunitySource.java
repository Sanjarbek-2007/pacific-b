package com.pacific.ingestion;

import com.pacific.opportunity.Opportunity;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Base class for any source backed by an RSS/Atom feed.
 * Subclasses just provide the feed URL and the metadata (type, countries, etc.).
 * Override {@link #enrich} to add source-specific normalisation.
 */
public abstract class RssOpportunitySource implements OpportunitySource {

    protected final Logger log = LoggerFactory.getLogger(getClass());

    /** The RSS/Atom feed URL. */
    protected abstract String feedUrl();

    /** Default opportunity type for items from this feed. */
    protected abstract String defaultType();

    @Override
    public List<Opportunity> fetch() throws Exception {
        List<Opportunity> out = new ArrayList<>();
        SyndFeedInput input = new SyndFeedInput();
        try (XmlReader reader = new XmlReader(URI.create(feedUrl()).toURL())) {
            SyndFeed feed = input.build(reader);
            for (SyndEntry entry : feed.getEntries()) {
                Opportunity o = new Opportunity();
                o.setSourceId(sourceId());
                o.setSourceName(sourceName());
                o.setType(defaultType());
                o.setTitle(entry.getTitle());
                o.setUrl(entry.getLink());
                String desc = entry.getDescription() != null
                        ? entry.getDescription().getValue()
                        : (entry.getContents().isEmpty() ? "" : entry.getContents().get(0).getValue());
                o.setDescription(stripHtml(desc));
                if (entry.getPublishedDate() != null) {
                    o.setPublishedAt(entry.getPublishedDate().toInstant());
                } else {
                    o.setPublishedAt(Instant.now());
                }
                enrich(o, entry);
                out.add(o);
            }
        }
        log.info("RSS source {} fetched {} entries", sourceId(), out.size());
        return out;
    }

    /** Hook for subclasses to set countries/age/eligibility from the entry. */
    protected void enrich(Opportunity o, SyndEntry entry) { }

    protected static String stripHtml(String html) {
        if (html == null) return "";
        return org.jsoup.Jsoup.parse(html).text();
    }
}
