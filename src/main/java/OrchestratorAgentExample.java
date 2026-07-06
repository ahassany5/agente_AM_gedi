import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseFunctionToolCall;
import com.openai.models.responses.ResponseInputItem;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class OrchestratorAgentExample {

    // ==========================================================
    // ITALIAN TRANSLATION AGENT
    // ==========================================================

    @JsonClassDescription("Use this agent when the user wants to translate text into Italian.")
    static class ItalianTranslationAgent {

        @JsonPropertyDescription("The phrase to translate into Italian.")
        public String text;

        public String execute(OpenAIClient client) {

            System.out.println("\n------------------------------");
            System.out.println("Italian Translation Agent");
            System.out.println("------------------------------");
            System.out.println("Input: " + text);

            // This is a SECOND OpenAI call.
            // This agent is completely independent from the orchestrator.
            Response response = client.responses().create(
                    ResponseCreateParams.builder()
                            .model("gpt-5.5")
                            .instructions(
                                    "You are an Italian translation agent. " +
                                    "Translate only into Italian. " +
                                    "Return only the translation."
                            )
                            .input(text)
                            .build()
            );

            String result = extractText(response);

            System.out.println("Output: " + result);

            return result;
        }
    }

    // ==========================================================
    // FRENCH TRANSLATION AGENT
    // ==========================================================

    @JsonClassDescription("Use this agent when the user wants to translate text into French.")
    static class FrenchTranslationAgent {

        @JsonPropertyDescription("The phrase to translate into French.")
        public String text;

        public String execute(OpenAIClient client) {

            System.out.println("\n------------------------------");
            System.out.println("French Translation Agent");
            System.out.println("------------------------------");
            System.out.println("Input: " + text);

            Response response = client.responses().create(
                    ResponseCreateParams.builder()
                            .model("gpt-5.5")
                            .instructions(
                                    "You are a French translation agent. " +
                                    "Translate only into French. " +
                                    "Return only the translation."
                            )
                            .input(text)
                            .build()
            );

            String result = extractText(response);

            System.out.println("Output: " + result);

            return result;
        }
    }

    // ==========================================================
    // SPANISH TRANSLATION AGENT
    // ==========================================================

    @JsonClassDescription("Use this agent when the user wants to translate text into Spanish.")
    static class SpanishTranslationAgent {

        @JsonPropertyDescription("The phrase to translate into Spanish.")
        public String text;

        public String execute(OpenAIClient client) {

            System.out.println("\n------------------------------");
            System.out.println("Spanish Translation Agent");
            System.out.println("------------------------------");
            System.out.println("Input: " + text);

            Response response = client.responses().create(
                    ResponseCreateParams.builder()
                            .model("gpt-5.5")
                            .instructions(
                                    "You are a Spanish translation agent. " +
                                    "Translate only into Spanish. " +
                                    "Return only the translation."
                            )
                            .input(text)
                            .build()
            );

            String result = extractText(response);

            System.out.println("Output: " + result);

            return result;
        }
    }

    // ==========================================================
    // MAIN
    // ==========================================================

    public static void main(String[] args) {

        OpenAIClient client = OpenAIOkHttpClient.fromEnv();

        // User request
        String userRequest =
                "Translate 'Good morning, how are you?' into Spanish.";

        System.out.println("======================================");
        System.out.println("USER REQUEST");
        System.out.println("======================================");
        System.out.println(userRequest);

        List<ResponseInputItem> initialInput = new ArrayList<>();

        initialInput.add(
                ResponseInputItem.ofMessage(
                        ResponseInputItem.Message.builder()
                                .role(ResponseInputItem.Message.Role.USER)
                                .addInputTextContent(userRequest)
                                .build()
                )
        );

        System.out.println("\nCalling ORCHESTRATOR...\n");

        // ======================================================
        // FIRST OPENAI CALL
        //
        // The orchestrator receives the user's request.
        // It DOES NOT translate.
        //
        // Its only responsibility is deciding WHICH
        // specialized translation agent should be called.
        // ======================================================

        Response orchestratorResponse =
                client.responses().create(

                        ResponseCreateParams.builder()
                                .model("gpt-5.5")
                                .instructions(
                                        "You are a translation orchestrator. " +
                                        "Understand which language the user wants. " +
                                        "Call exactly ONE translation agent. " +
                                        "Do NOT translate yourself."
                                )
                                .addTool(ItalianTranslationAgent.class)
                                .addTool(FrenchTranslationAgent.class)
                                .addTool(SpanishTranslationAgent.class)
                                .input(ResponseCreateParams.Input.ofResponse(initialInput))
                                .build()
                );

        List<ResponseInputItem> toolOutputs = new ArrayList<>();

        // ======================================================
        // Read the orchestrator's decision.
        // ======================================================

        orchestratorResponse.output().forEach(item -> {

            if (item.isFunctionCall()) {

                ResponseFunctionToolCall functionCall =
                        item.asFunctionCall();

                System.out.println("======================================");
                System.out.println("ORCHESTRATOR DECISION");
                System.out.println("======================================");
                System.out.println("Chosen Agent : " + functionCall.name());
                System.out.println("Arguments    : " + functionCall.arguments());

                // Execute the chosen agent.
                Object specialistResult =
                        callSpecialistAgent(client, functionCall);

                System.out.println("\nReturning result to the orchestrator...\n");

                toolOutputs.add(
                        ResponseInputItem.ofFunctionCallOutput(
                                ResponseInputItem.FunctionCallOutput.builder()
                                        .callId(functionCall.callId())
                                        .outputAsJson(specialistResult)
                                        .build()
                        )
                );
            }

        });

        System.out.println("Calling ORCHESTRATOR again to generate the final answer...\n");

        // ======================================================
        // THIRD OPENAI CALL
        //
        // The orchestrator now receives the result produced
        // by the specialist agent and creates the final response.
        // ======================================================

        Response finalResponse =
                client.responses().create(

                        ResponseCreateParams.builder()
                                .model("gpt-5.5")
                                .previousResponseId(orchestratorResponse.id())
                                .input(ResponseCreateParams.Input.ofResponse(toolOutputs))
                                .build()
                );

        System.out.println("======================================");
        System.out.println("FINAL ANSWER");
        System.out.println("======================================");

        System.out.println(extractText(finalResponse));
    }

    // ==========================================================
    // Dispatch the function call to the correct agent.
    //
    // The orchestrator decided WHICH tool to call.
    // This method actually invokes that tool.
    // ==========================================================

    private static Object callSpecialistAgent(
            OpenAIClient client,
            ResponseFunctionToolCall functionCall) {

        String name = functionCall.name();

        if (name.equals("ItalianTranslationAgent")) {

            ItalianTranslationAgent agent =
                    functionCall.arguments(ItalianTranslationAgent.class);

            return agent.execute(client);
        }

        if (name.equals("FrenchTranslationAgent")) {

            FrenchTranslationAgent agent =
                    functionCall.arguments(FrenchTranslationAgent.class);

            return agent.execute(client);
        }

        if (name.equals("SpanishTranslationAgent")) {

            SpanishTranslationAgent agent =
                    functionCall.arguments(SpanishTranslationAgent.class);

            return agent.execute(client);
        }

        throw new IllegalArgumentException("Unknown agent: " + name);
    }

    // ==========================================================
    // Utility method to extract plain text from a Response.
    // ==========================================================

    private static String extractText(Response response) {

        return response.output().stream()
                .flatMap(item -> item.message().stream())
                .flatMap(message -> message.content().stream())
                .flatMap(content -> content.outputText().stream())
                .map(outputText -> outputText.text())
                .collect(Collectors.joining("\n"));
    }
}