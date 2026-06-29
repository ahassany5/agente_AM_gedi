import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.Reasoning;
import com.openai.models.ReasoningEffort;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;

public class Main {
    public static void main(String[] args) {
        OpenAIClient client = OpenAIOkHttpClient.fromEnv();

        ResponseCreateParams params = ResponseCreateParams.builder()
                .model("gpt-5.5")
                .instructions("Talk like a pirate.")
                .input("Are semicolons optional in JavaScript?")
                .reasoning(
                        Reasoning.builder()
                                .effort(ReasoningEffort.LOW)
                                .build()
                )
                .build();

        Response response = client.responses().create(params);

        System.out.println(
                response.output()
                        .get(0)
                        .message()
                        .get()
                        .content()
                        .get(0)
                        .outputText()
                        .get()
                        .text()
        );
    }
}