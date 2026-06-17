package com.pacific.ingestion.sources;

import com.pacific.ingestion.RssOpportunitySource;
import com.pacific.opportunity.Opportunity;
import com.rometools.rome.feed.synd.SyndEntry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * EXAMPLE source: an RSS feed of scholarships. Disabled by default (no real feed
 * URL configured). Set pacific.sources.example-rss.url to enable.
 *
 * Use this as a template: copy it, point feedUrl() at a real feed, and set the
 * default type + eligibility in enrich().
 */
@Component
public class ExampleScholarshipRssSource extends RssOpportunitySource {

    @Value("${pacific.sources.example-rss.url:}")
    private String url;

    @Override public String sourceId() { return "example.scholarships.rss"; }
    @Override public String sourceName() { return "Example Scholarships (RSS)"; }
    @Override protected String feedUrl() { return url; }
    @Override protected String defaultType() { return "scholarship"; }

    @Override public boolean scheduled() { return url != null && !url.isBlank(); }

    @Override
    protected void enrich(Opportunity o, SyndEntry entry) {
        // Example: tag everything as globally open and student-oriented.
        o.setJobStatuses(List.of("student"));
        o.setTags(List.of("scholarship", "education"));
    }
}
