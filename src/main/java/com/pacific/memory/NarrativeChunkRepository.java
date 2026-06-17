package com.pacific.memory;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface NarrativeChunkRepository extends JpaRepository<NarrativeChunk, UUID>, NarrativeChunkSearch {
    List<NarrativeChunk> findByUserIdOrderByCreatedAtDesc(UUID userId);
}

interface NarrativeChunkSearch {
    /** Write the embedding for an already-persisted chunk (native, casts text -> vector). */
    void updateEmbedding(UUID chunkId, float[] embedding);

    /** k-NN cosine search scoped to a user. */
    List<NarrativeChunk> semanticSearch(UUID userId, float[] queryEmbedding, int topK);
}

@Repository
class NarrativeChunkSearchImpl implements NarrativeChunkSearch {

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional
    public void updateEmbedding(UUID chunkId, float[] embedding) {
        em.createNativeQuery("UPDATE narrative_chunks SET embedding = CAST(:v AS vector) WHERE id = :id")
                .setParameter("v", toVectorLiteral(embedding))
                .setParameter("id", chunkId)
                .executeUpdate();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<NarrativeChunk> semanticSearch(UUID userId, float[] queryEmbedding, int topK) {
        return em.createNativeQuery("""
                SELECT id, user_id, text, source, created_at
                FROM narrative_chunks
                WHERE user_id = :uid AND embedding IS NOT NULL
                ORDER BY embedding <=> CAST(:qv AS vector)
                LIMIT :k
                """, NarrativeChunk.class)
                .setParameter("uid", userId)
                .setParameter("qv", toVectorLiteral(queryEmbedding))
                .setParameter("k", topK)
                .getResultList();
    }

    /** pgvector text format: [0.1,0.2,0.3] */
    static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}
