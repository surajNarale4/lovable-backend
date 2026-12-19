package io.suraj.projects.lovable.config;


import com.openai.client.OpenAIClient;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class AiConfig {


    @Bean("lmStudioChatClient")
    public ChatClient lmStudio(
            @Value("${lmstudio.base-url}") String baseUrl,
            @Value("${lmstudio.model}") String model) {

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(baseUrl)
                .apiKey("lm-studio")
                .model(model)
                .temperature(0.7)
                .timeout(Duration.ofMinutes(10))   // default is 60 seconds
                .maxRetries(2)                     // see below
                .build();

        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .options(options)
                .build();

        return ChatClient.builder(chatModel)
                .defaultSystem("You are a helpful assistant.")
                .build();

    }

    @Bean("geminiChatClient")
    public ChatClient gemini(
            @Qualifier("googleGenAiChatModel") ChatModel geminiChatModel) {

        return ChatClient.builder(geminiChatModel)
                .defaultAdvisors(
                        new SimpleLoggerAdvisor()
                )
                .build();
    }


    @Bean("ollamaChatClient")
    public ChatClient ollama(@Qualifier("ollamaChatModel") ChatModel ollamaChatModel){
        return ChatClient.builder(ollamaChatModel).build();
    }

    @Bean("openAiChatClient")
    public ChatClient openAi(@Qualifier("openAiChatModel") ChatModel openAiChatModel){
        return ChatClient.builder(openAiChatModel)
                .defaultAdvisors(
                        new SimpleLoggerAdvisor()
                )
                .build();
    }




}
