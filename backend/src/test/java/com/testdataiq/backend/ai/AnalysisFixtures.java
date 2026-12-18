package com.testdataiq.backend.ai;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.testdataiq.backend.ai.rag.KnowledgeRetriever;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/** Fakes for the LLM and MCP seams, so analysis tests need neither a network nor an API key. */
final class AnalysisFixtures {

    static final String SCHEMA_TOOL = "testdataiq_get_supported_schema";
    static final String BOUNDARY_TOOL = "testdataiq_get_boundary_values";

    static final String VALID_REPLY = """
            {"datasetName":"Customer Registration",
             "rules":[{"field":"age","operator":"MIN","value":"18"},
                      {"field":"age","operator":"MAX","value":"65"},
                      {"field":"email","operator":"UNIQUE"},
                      {"field":"accountBalance","operator":"MIN","value":"0"}],
             "unsupportedRequirements":[],"clarificationQuestions":[],"warnings":[]}""";

    private AnalysisFixtures() {
    }

    static AiSettings settings() {
        return new AiSettings("test-key-not-real", "test/model", "0.0", "2000");
    }

    /** A tool callback with a fixed behavior. Counts its calls. */
    static final class FakeTool implements ToolCallback {
        private final ToolDefinition definition;
        private final Function<String, String> behavior;
        final List<String> inputs = new ArrayList<>();

        FakeTool(String name, Function<String, String> behavior) {
            this.definition = ToolDefinition.builder().name(name).description("fake " + name)
                    .inputSchema("{\"type\":\"object\"}").build();
            this.behavior = behavior;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String toolInput) {
            inputs.add(toolInput);
            return behavior.apply(toolInput);
        }
    }

    static FakeTool okTool(String name) {
        return new FakeTool(name, in -> "{\"ok\":true}");
    }

    static FakeTool failingTool(String name, String message) {
        return new FakeTool(name, in -> {
            throw new IllegalStateException(message);
        });
    }

    static McpToolSource tools(ToolCallback... callbacks) {
        return () -> List.of(callbacks);
    }

    /**
     * A fake LLM. The script receives the tools the analyzer passed in (already wrapped by the recorder),
     * may call them like a real model would, and returns the reply text.
     */
    static final class ScriptedGateway implements LlmGateway {
        private final BiFunction<String, List<ToolCallback>, String> script;
        int calls;
        String lastSystemPrompt;
        String lastUserPrompt;

        ScriptedGateway(BiFunction<String, List<ToolCallback>, String> script) {
            this.script = script;
        }

        @Override
        public String complete(String systemPrompt, String userPrompt, List<ToolCallback> tools) {
            calls++;
            lastSystemPrompt = systemPrompt;
            lastUserPrompt = userPrompt;
            return script.apply(userPrompt, tools);
        }
    }

    /** A model that behaves as instructed: calls the schema tool, then the boundary tool, then answers. */
    static ScriptedGateway obedientModel(String reply) {
        return new ScriptedGateway((user, tools) -> {
            call(tools, "get_supported_schema", "{}");
            call(tools, "get_boundary_values", "{\"rules\":[]}");
            return reply;
        });
    }

    static String call(List<ToolCallback> tools, String logicalName, String input) {
        ToolCallback tool = tools.stream()
                .filter(t -> t.getToolDefinition().name().endsWith(logicalName))
                .findFirst().orElseThrow();
        return tool.call(input);
    }

    static RequirementAnalyzer analyzer(LlmGateway gateway, McpToolSource source) {
        return analyzer(gateway, source, noMatchKnowledge());
    }

    static RequirementAnalyzer analyzer(LlmGateway gateway, McpToolSource source, KnowledgeRetriever knowledge) {
        return new RequirementAnalyzer(settings(), gateway, source, knowledge);
    }

    /** Retrieval stub with a fixed answer. Mockito means no index, no embedding model, and no network. */
    static KnowledgeRetriever knowledge(KnowledgeRetriever.Result result) {
        KnowledgeRetriever retriever = mock(KnowledgeRetriever.class);
        when(retriever.retrieve(anyString())).thenReturn(result);
        return retriever;
    }

    static KnowledgeRetriever noMatchKnowledge() {
        return knowledge(new KnowledgeRetriever.Result(KnowledgeRetriever.Status.NO_MATCHES, List.of(), "no match"));
    }

    static AnalysisRequest request(String text) {
        return new AnalysisRequest(text);
    }
}
