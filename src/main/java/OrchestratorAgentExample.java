import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;

import com.openai.models.files.FileCreateParams;
import com.openai.models.files.FileObject;
import com.openai.models.files.FilePurpose;

import com.openai.models.vectorstores.VectorStore;
import com.openai.models.vectorstores.VectorStoreCreateParams;
import com.openai.models.vectorstores.files.FileRetrieveParams;
import com.openai.models.vectorstores.files.VectorStoreFile;

import com.openai.models.responses.FileSearchTool;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseFunctionToolCall;
import com.openai.models.responses.ResponseInputItem;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class OrchestratorAgentExample {

    static String italianVectorStoreId;
    static String frenchVectorStoreId;
    static String spanishVectorStoreId;

    @JsonClassDescription("Use this agent when the user wants to translate text into Italian.")
    static class ItalianTranslationAgent {
        @JsonPropertyDescription("The text to translate into Italian.")
        public String text;

        public String execute(OpenAIClient client) {
            System.out.println("\n[ITALIAN AGENT] Using Italian PDF rules...");
            return translateWithPdf(client, text, italianVectorStoreId,
                    "You are an Italian translation agent. " +
                    "Use the Italian rules PDF as your main source. " +
                    "Return only the final translation.");
        }
    }

    @JsonClassDescription("Use this agent when the user wants to translate text into French.")
    static class FrenchTranslationAgent {
        @JsonPropertyDescription("The text to translate into French.")
        public String text;

        public String execute(OpenAIClient client) {
            System.out.println("\n[FRENCH AGENT] Using French PDF rules...");
            return translateWithPdf(client, text, frenchVectorStoreId,
                    "You are a French translation agent. " +
                    "Use the French rules PDF as your main source. " +
                    "Return only the final translation.");
        }
    }

    @JsonClassDescription("Use this agent when the user wants to translate text into Spanish.")
    static class SpanishTranslationAgent {
        @JsonPropertyDescription("The text to translate into Spanish.")
        public String text;

        public String execute(OpenAIClient client) {
            System.out.println("\n[SPANISH AGENT] Using Spanish PDF rules...");
            return translateWithPdf(client, text, spanishVectorStoreId,
                    "You are a Spanish translation agent. " +
                    "Use the Spanish rules PDF as your main source. " +
                    "Return only the final translation.");
        }
    }

    public static void main(String[] args) throws Exception {

        OpenAIClient client = OpenAIOkHttpClient.fromEnv();

        String italianPdfPath = "C:/Users/a.hassany/Downloads/italian_rules.pdf";
        String frenchPdfPath = "C:/Users/a.hassany/Downloads/french_rules.pdf";
        String spanishPdfPath = "C:/Users/a.hassany/Downloads/spanish_rules.pdf";

        System.out.println("Preparing PDF knowledge bases...");

        italianVectorStoreId = createVectorStoreFromPdf(client, italianPdfPath, "Italian rules");
        frenchVectorStoreId = createVectorStoreFromPdf(client, frenchPdfPath, "French rules");
        spanishVectorStoreId = createVectorStoreFromPdf(client, spanishPdfPath, "Spanish rules");

        String userRequest =
                "Translate 'Good morning, how are you?' into Italian. Use the language-specific rules.";

        System.out.println("\n======================================");
        System.out.println("USER REQUEST");
        System.out.println("======================================");
        System.out.println(userRequest);

        List<ResponseInputItem> initialInput = new ArrayList<>();

        initialInput.add(ResponseInputItem.ofMessage(
                ResponseInputItem.Message.builder()
                        .role(ResponseInputItem.Message.Role.USER)
                        .addInputTextContent(userRequest)
                        .build()
        ));

        System.out.println("\n[ORCHESTRATOR] Choosing the correct agent...");

        Response orchestratorResponse = client.responses().create(
                ResponseCreateParams.builder()
                        .model("gpt-5.5")
                        .instructions(
                                "You are a translation orchestrator. " +
                                "Your only job is to understand the requested target language. " +
                                "Then call exactly one specialist translation agent. " +
                                "Do not translate by yourself."
                        )
                        .addTool(ItalianTranslationAgent.class)
                        .addTool(FrenchTranslationAgent.class)
                        .addTool(SpanishTranslationAgent.class)
                        .input(ResponseCreateParams.Input.ofResponse(initialInput))
                        .build()
        );

        final Object[] finalResult = new Object[1];

        orchestratorResponse.output().forEach(item -> {
            if (item.isFunctionCall()) {
                ResponseFunctionToolCall functionCall = item.asFunctionCall();

                System.out.println("\n======================================");
                System.out.println("ORCHESTRATOR DECISION");
                System.out.println("======================================");
                System.out.println("Chosen agent : " + functionCall.name());
                System.out.println("Arguments    : " + functionCall.arguments());

                finalResult[0] = callSpecialistAgent(client, functionCall);
            }
        });

        System.out.println("\n======================================");
        System.out.println("FINAL ANSWER");
        System.out.println("======================================");
        System.out.println(finalResult[0]);
    }

    private static Object callSpecialistAgent(OpenAIClient client, ResponseFunctionToolCall functionCall) {
        String name = functionCall.name();

        if (name.equals("ItalianTranslationAgent")) {
            ItalianTranslationAgent agent = functionCall.arguments(ItalianTranslationAgent.class);
            return agent.execute(client);
        }

        if (name.equals("FrenchTranslationAgent")) {
            FrenchTranslationAgent agent = functionCall.arguments(FrenchTranslationAgent.class);
            return agent.execute(client);
        }

        if (name.equals("SpanishTranslationAgent")) {
            SpanishTranslationAgent agent = functionCall.arguments(SpanishTranslationAgent.class);
            return agent.execute(client);
        }

        throw new IllegalArgumentException("Unknown agent: " + name);
    }

    private static String translateWithPdf(
            OpenAIClient client,
            String text,
            String vectorStoreId,
            String instructions
    ) {
        Response response = client.responses().create(
                ResponseCreateParams.builder()
                        .model("gpt-5.5")
                        .instructions(instructions)
                        .input(text)
                        .addTool(
                                FileSearchTool.builder()
                                        .addVectorStoreId(vectorStoreId)
                                        .build()
                        )
                        .build()
        );

        return extractText(response);
    }

    private static String createVectorStoreFromPdf(
            OpenAIClient client,
            String pdfPath,
            String vectorStoreName
    ) throws Exception {

        FileObject uploadedFile = client.files().create(
                FileCreateParams.builder()
                        .file(Paths.get(pdfPath))
                        .purpose(FilePurpose.ASSISTANTS)
                        .build()
        );

        System.out.println("Uploaded PDF: " + pdfPath);
        System.out.println("File ID: " + uploadedFile.id());

        VectorStore vectorStore = client.vectorStores().create(
                VectorStoreCreateParams.builder()
                        .name(vectorStoreName)
                        .build()
        );

        System.out.println("Created vector store: " + vectorStore.id());

        client.vectorStores().files().create(
                com.openai.models.vectorstores.files.FileCreateParams.builder()
                        .vectorStoreId(vectorStore.id())
                        .fileId(uploadedFile.id())
                        .build()
        );

        System.out.println("Indexing PDF...");

        while (true) {
            VectorStoreFile checkedFile = client.vectorStores().files().retrieve(
                    FileRetrieveParams.builder()
                            .vectorStoreId(vectorStore.id())
                            .fileId(uploadedFile.id())
                            .build()
            );

            String status = checkedFile.status().toString();
            System.out.println("Index status for " + vectorStoreName + ": " + status);

            if (status.equalsIgnoreCase("COMPLETED")) {
                break;
            }

            if (status.equalsIgnoreCase("FAILED")) {
                throw new RuntimeException("PDF indexing failed for: " + pdfPath);
            }

            Thread.sleep(3000);
        }

        return vectorStore.id();
    }

    private static String extractText(Response response) {
        return response.output().stream()
                .flatMap(item -> item.message().stream())
                .flatMap(message -> message.content().stream())
                .flatMap(content -> content.outputText().stream())
                .map(outputText -> outputText.text())
                .collect(Collectors.joining("\n"));
    }
}