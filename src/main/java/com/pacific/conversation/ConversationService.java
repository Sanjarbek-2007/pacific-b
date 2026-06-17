package com.pacific.conversation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacific.cases.CaseService;
import com.pacific.llm.GeminiClient;
import com.pacific.llm.LlmDtos;
import com.pacific.memory.MemoryService;
import com.pacific.search.SearchTool;
import com.pacific.search.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Orchestrates one user turn end-to-end:
 *
 *   1. Persist the user's message.
 *   2. Kick off async memory ingest (embed + fact extract).
 *   3. Kick off case classifier.
 *   4. Build the prompt: system + last N messages.
 *   5. Call Gemini with ALL search tools registered. The model decides what
 *      it needs to fetch and emits functionCall parts.
 *   6. We execute each tool call, append the result, and call Gemini again.
 *      Loop until the model returns plain text (or we hit a budget).
 *   7. Persist the assistant message and return.
 *
 * This implements the "search engine for each response" requirement: the AI
 * has a registry of retrieval capabilities and dynamically pulls what it needs.
 */
@Service
public class ConversationService {

    private static final Logger log = LoggerFactory.getLogger(ConversationService.class);
    private static final int HISTORY_LIMIT = 20;
    private static final int MAX_TOOL_ROUNDS = 6;

    private final MessageRepository messages;
    private final MemoryService memory;
    private final CaseService cases;
    private final GeminiClient gemini;
    private final ToolRegistry tools;
    private final ObjectMapper mapper = new ObjectMapper();

    public ConversationService(MessageRepository messages,
                               MemoryService memory,
                               CaseService cases,
                               GeminiClient gemini,
                               ToolRegistry tools) {
        this.messages = messages;
        this.memory = memory;
        this.cases = cases;
        this.gemini = gemini;
        this.tools = tools;
    }

    public List<Message> history(UUID userId, int limit) {
        return messages.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, limit))
                .stream().sorted(Comparator.comparing(Message::getCreatedAt)).toList();
    }

    @Transactional
    public Message reply(UUID userId, String userText) {
        // 1. Persist user message
        Message userMsg = new Message();
        userMsg.setUserId(userId);
        userMsg.setRole("user");
        userMsg.setContent(userText);
        userMsg = messages.save(userMsg);

        // 2 + 3. Memory + case side-effects (don't block the response too long)
        try { memory.ingest(userId, userText, "chat"); }
        catch (Exception e) { log.warn("Memory ingest failed: {}", e.getMessage()); }
        try { cases.analyzeMessage(userId, userText); }
        catch (Exception e) { log.warn("Case analysis failed: {}", e.getMessage()); }

        // 4. Build prompt: last N messages
        List<LlmDtos.ChatMessage> conv = new ArrayList<>();
        List<Message> recent = history(userId, HISTORY_LIMIT);
        for (Message m : recent) {
            if ("user".equals(m.getRole()) || "assistant".equals(m.getRole())) {
                conv.add(new LlmDtos.ChatMessage(m.getRole(), m.getContent()));
            }
        }

        String systemInstruction = """
                You are Pacific — a personal life navigator. Your job is to help the user
                navigate their life: find opportunities (scholarships, subsidies, grants,
                programs, legal rights), keep track of their problems, and act before
                deadlines.

                Rules:
                  - Always ground your answer in what you know about THIS user.
                  - Before answering anything personal, call get_profile and search_memory
                    to make sure you have the right context.
                  - When the user asks about possibilities, call search_opportunities or
                    list_recommendations.
                  - Be honest. If you don't know, say so. Never invent eligibility.
                  - Reply in the user's language. Be concise and direct.
                """;

        // 5 + 6. Agentic loop
        String finalText = agenticLoop(userId, conv, systemInstruction);

        // 7. Persist assistant message
        Message asstMsg = new Message();
        asstMsg.setUserId(userId);
        asstMsg.setRole("assistant");
        asstMsg.setContent(finalText);
        return messages.save(asstMsg);
    }

    private String agenticLoop(UUID userId, List<LlmDtos.ChatMessage> conv, String systemInstruction) {
        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            LlmDtos.ChatResult res;
            try {
                res = gemini.chat(conv, tools.declarations(), systemInstruction, 0.4);
            } catch (Exception e) {
                log.error("LLM call failed: {}", e.getMessage());
                return "Sorry, I'm having trouble reaching the model right now.";
            }

            // If the model chose to call tools, execute them and feed results back.
            if (res.toolCalls() != null && !res.toolCalls().isEmpty()) {
                StringBuilder toolResults = new StringBuilder();
                toolResults.append("TOOL RESULTS:\n");
                for (LlmDtos.ToolCall call : res.toolCalls()) {
                    SearchTool tool = tools.get(call.name());
                    if (tool == null) {
                        toolResults.append(call.name()).append(": <unknown tool>\n");
                        continue;
                    }
                    try {
                        Object result = tool.execute(userId, call.args());
                        String json = mapper.writeValueAsString(result);
                        toolResults.append(call.name()).append("(")
                                .append(mapper.writeValueAsString(call.args()))
                                .append(") => ").append(json).append("\n");
                    } catch (Exception e) {
                        toolResults.append(call.name()).append(": <error ")
                                .append(e.getMessage()).append(">\n");
                    }
                }
                // Append as a user-role message that contains the tool results.
                // (Gemini supports a richer functionResponse part, but a plain
                // user message also works reliably across providers.)
                conv.add(LlmDtos.ChatMessage.user(toolResults.toString()));
                continue;
            }

            // Model produced a final text answer.
            return res.text() == null ? "" : res.text();
        }
        log.warn("Agentic loop hit MAX_TOOL_ROUNDS without final text");
        return "I gathered some context but couldn't finish the answer. Could you ask again more specifically?";
    }
}
