package io.suraj.projects.lovable.service.impl;

import io.suraj.projects.lovable.entity.*;
import io.suraj.projects.lovable.entity.enums.ChatEventType;
import io.suraj.projects.lovable.entity.enums.MessageRole;
import io.suraj.projects.lovable.llm.LlmResponseParser;
import io.suraj.projects.lovable.llm.advisor.FilePathAdvisor;
import io.suraj.projects.lovable.error.ResourseNotFoundException;
import io.suraj.projects.lovable.llm.Prompt;
import io.suraj.projects.lovable.llm.tool.CodeGenerationTools;
import io.suraj.projects.lovable.repository.*;
import io.suraj.projects.lovable.security.SecurityExpressions;
import io.suraj.projects.lovable.service.AiGenerationService;
import io.suraj.projects.lovable.service.ProjectFileService;
import io.suraj.projects.lovable.service.UsageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class AiGenerationServiceImpl implements AiGenerationService {


    private final ChatClient chatClient;
    private final LlmResponseParser llmResponseParser;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectFileService projectFileService;
    private final ChatSessionRepository chatSessionRepository;
    private final static Pattern FILE_TAG_PATTERN = Pattern.compile("<file path=\"([^\"]+)\">(.*?)</file>",Pattern.DOTALL);
    private final FilePathAdvisor filePathAdvisor;
    private final UsageService usageService;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatEventRepository chatEventRepository;




    public AiGenerationServiceImpl(Map<String,ChatClient> chatClients ,
                                   @Value("${spring.ai.chat-client}") String chatClientName, LlmResponseParser llmResponseParser,
                                   ProjectRepository projectRepository,
                                   UserRepository userRepository,
                                   ProjectFileService projectFileService,
                                   ChatSessionRepository chatSessionRepository,
                                   FilePathAdvisor filePathAdvisor, UsageService usageService, ChatMessageRepository chatMessageRepository, ChatEventRepository chatEventRepository){
        this.llmResponseParser = llmResponseParser;
        this.usageService = usageService;
        this.chatMessageRepository = chatMessageRepository;
        this.chatEventRepository = chatEventRepository;

        this.chatClient= getChatClient(chatClients,chatClientName);

        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.projectFileService = projectFileService;
        this.chatSessionRepository = chatSessionRepository;
        this.filePathAdvisor = filePathAdvisor;
    }

    private ChatClient getChatClient(Map<String, ChatClient> chatClients, String chatClientName) {
        ChatClient chatClient =chatClients.get(chatClientName);
        if(chatClient == null){
            log.info("mentioned chat client in application level is invalid: {}",chatClientName);
            log.info("changing chat client to ollamaChatClient as OpenAiChatClient is null ");
            return chatClients.get("ollamaChatClient");
        }
        log.info("application is using {} chat client",chatClientName);
       return chatClient;
    }


    @Override
    @PreAuthorize("@security.hasEditPermission(#projectId)")
    public Flux<String> streamResponse(String message, Long projectId) {

        String userId = SecurityExpressions.getUserId();
        // String userId = "k";
        StringBuffer responseBuffer = new StringBuffer();
        CodeGenerationTools generationTools = new CodeGenerationTools(projectFileService,projectId);

        ChatSession chatSession = createChatSessionIfNotExist(projectId,userId);

        //projectId = 1L;
        Map<String,Object> advisorParams= Map.of(
                "userId",userId,
                "projectId",projectId
        );

        AtomicReference<Long>  startTime = new AtomicReference<>(System.currentTimeMillis());
        AtomicReference<Long> endTime = new AtomicReference<>(0L);
        AtomicReference<Usage> usage = new AtomicReference<>();
//        Long finalProjectId = projectId;
        return chatClient.prompt()
                .system(Prompt.SYSTEM_PROMPT)
                .user(message)
                .tools(generationTools)
                .advisors(advisorSpec -> {
                            advisorSpec.advisors(filePathAdvisor);
                            advisorSpec.params(advisorParams);
                        }
                )
                .stream()
                .chatResponse()
                .doOnNext(response->{
                   // response.getMetadata().getPromptMetadata().forEach(p-> log.debug("prompt index :{}",p));

                    String re= response.getResult().getOutput().getText();
                    endTime.set(System.currentTimeMillis());
                    usage.set(response.getMetadata().getUsage());
                    responseBuffer.append(re);
                })
                .doOnComplete(()->{


                    Schedulers.boundedElastic().schedule(()->
                    {
                        Long duration = (endTime.get() - startTime.get())/1000;
                        finalizeChats(message, chatSession, responseBuffer.toString(), duration, usage.get());
                    });

                })
                .doOnError(error->{
                    log.error("error during streaming project id :{}", projectId);
                })
                .map(response-> Objects.requireNonNull(Objects.requireNonNull(response.getResult()).getOutput().getText()));
    }

    public void finalizeChats(String userMessage , ChatSession chatSession, String fullText, Long duration, Usage usage){
        Long projectId = chatSession.getProject().getId();

        if(usage != null) {
            int totalTokens = usage.getTotalTokens();
            usageService.recordTokenUsage(chatSession.getUser().getId(), totalTokens);
        }

        chatMessageRepository.save(
                ChatMessage.builder()
                        .chatSession(chatSession)
                        .role(MessageRole.USER)
                        .content(userMessage)
                        .tokenUsed(usage.getPromptTokens())
                        .build()
        );
        ChatMessage assistantChatMessage = ChatMessage.builder()
                .role(MessageRole.ASSISTANT)
                .content("Assistant Message here...")
                .chatSession(chatSession)
                .tokenUsed(usage.getCompletionTokens())
                .build();

        assistantChatMessage = chatMessageRepository.save(assistantChatMessage);
        List<ChatEvent> chatEventList = llmResponseParser.parseChatEvents(fullText, assistantChatMessage);
        chatEventList.add(ChatEvent.builder()
                .type(ChatEventType.THOUGHT)
                .chatMessage(assistantChatMessage)
                .content("Thought for "+duration+"s")
                .sequenceOrder(0)
                .build());

        chatEventList.stream()
                .filter(e -> e.getType() == ChatEventType.FILE_EDIT)
                .forEach(e -> projectFileService.saveFile(projectId, e.getFilePath(), e.getContent()));

        chatEventRepository.saveAll(chatEventList);

    }

    private void parseAndSaveFile(StringBuffer responseBuffer, Long projectId) {

        Matcher matcher = FILE_TAG_PATTERN.matcher(responseBuffer);

        while(matcher.find()){
            String filePath = matcher.group(1);
            log.info("file path is "+ filePath);
            String fileContent = matcher.group(2);

            projectFileService.saveFile(projectId,filePath,fileContent);
        }
    }

    private ChatSession createChatSessionIfNotExist(Long projectId, String userId) {

        ChatSessionId chatSessionId = new ChatSessionId(projectId,userId);
        ChatSession chatSession=chatSessionRepository.findById(chatSessionId).orElse(null);

        if(chatSession==null){
            Project project = projectRepository.findById(projectId).orElseThrow(()->new ResourseNotFoundException("project not found with project id "+projectId));
            User user = userRepository.findById(userId).orElseThrow(()->new ResourseNotFoundException("user not found with user id "+userId));

           chatSession  = ChatSession.builder()
                    .user(user)
                    .project(project)
                    .id(chatSessionId)
                    .build();
            chatSessionRepository.save(chatSession);
        }
        return chatSession;
    }
}
