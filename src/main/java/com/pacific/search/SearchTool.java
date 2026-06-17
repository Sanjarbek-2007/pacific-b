package com.pacific.search;

import com.pacific.llm.LlmDtos;

import java.util.Map;
import java.util.UUID;

/**
 * A SearchTool is one capability that the AI can invoke during a conversation
 * to retrieve data from somewhere. Every tool exposes a Gemini function
 * declaration so the model knows when and how to call it.
 *
 * This is the heart of the "search engine for each response" requirement:
 * instead of dumping all data into the prompt, the model decides what to fetch.
 */
public interface SearchTool {

    /** Unique tool name (used by the model's functionCall.name). */
    String name();

    /** Gemini function declaration including JSON schema for parameters. */
    LlmDtos.ToolDef declaration();

    /** Execute the tool. Returned object will be JSON-serialised back to the model. */
    Object execute(UUID userId, Map<String, Object> args);
}
