import java.nio.file.Paths;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;

import com.openai.models.files.FileCreateParams;
import com.openai.models.files.FileObject;
import com.openai.models.files.FilePurpose;

import com.openai.models.vectorstores.VectorStore;
import com.openai.models.vectorstores.VectorStoreCreateParams;

import com.openai.models.vectorstores.files.VectorStoreFile;
import com.openai.models.vectorstores.files.FileRetrieveParams;

import com.openai.models.responses.FileSearchTool;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;

public class PdfAgentExample {

    public static void main(String[] args) throws Exception {

        OpenAIClient client = OpenAIOkHttpClient.fromEnv();

        String pdfPath = "C:/Users/a.hassany/Downloads/GiulioCesare.pdf";

        String domanda = "Riassumi il contenuto principale di questo PDF.";

        FileObject uploadedFile = client.files().create(
                FileCreateParams.builder()
                        .file(Paths.get(pdfPath))
                        .purpose(FilePurpose.ASSISTANTS)
                        .build()
        );

        System.out.println("File caricato: " + uploadedFile.id());

        VectorStore vectorStore = client.vectorStores().create(
                VectorStoreCreateParams.builder()
                        .name("Archivio PDF Java")
                        .build()
        );

        System.out.println("Vector Store creato: " + vectorStore.id());

        VectorStoreFile vectorStoreFile = client.vectorStores().files().create(
                com.openai.models.vectorstores.files.FileCreateParams.builder()
                        .vectorStoreId(vectorStore.id())
                        .fileId(uploadedFile.id())
                        .build()
        );

        System.out.println("File associato al Vector Store. Indicizzazione in corso...");

        while (true) {
            VectorStoreFile checkedFile = client.vectorStores().files().retrieve(
                    FileRetrieveParams.builder()
                            .vectorStoreId(vectorStore.id())
                            .fileId(uploadedFile.id())
                            .build()
            );

            String status = checkedFile.status().toString();
            System.out.println("Status: " + status);

            if (status.equalsIgnoreCase("COMPLETED")) {
                break;
            }

            if (status.equalsIgnoreCase("FAILED")) {
                throw new RuntimeException("Indicizzazione fallita.");
            }

            Thread.sleep(3000);
        }

        Response response = client.responses().create(
                ResponseCreateParams.builder()
                        .model("gpt-5.5")
                        .instructions("Rispondi in italiano. Usa il PDF caricato come fonte principale.")
                        .input(domanda)
                        .addTool(
                                FileSearchTool.builder()
                                        .addVectorStoreId(vectorStore.id())
                                        .build()
                        )
                        .build()
        );

        String output = response.output().stream()
                .flatMap(item -> item.message().stream())
                .flatMap(message -> message.content().stream())
                .flatMap(content -> content.outputText().stream())
                .map(outputText -> outputText.text())
                .collect(java.util.stream.Collectors.joining("\n"));

        System.out.println("\nRisposta agente:");
        System.out.println(output);
    }
}