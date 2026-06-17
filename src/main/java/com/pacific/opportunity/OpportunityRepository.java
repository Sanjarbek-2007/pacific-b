package com.pacific.opportunity;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface OpportunityRepository extends MongoRepository<Opportunity, String> {
    List<Opportunity> findByCountriesContaining(String country);
    List<Opportunity> findBySourceId(String sourceId);
}
