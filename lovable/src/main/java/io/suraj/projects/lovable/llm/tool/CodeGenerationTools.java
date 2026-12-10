package io.suraj.projects.lovable.llm.tool;

import io.suraj.projects.lovable.service.ProjectFileService;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;


@Slf4j
public class CodeGenerationTools {

    private final ProjectFileService projectFileService;
    private final Long projectId;
    public CodeGenerationTools(ProjectFileService projectFileService , Long projectId){
        this.projectFileService=projectFileService;
        this.projectId=projectId;
    }
    @Tool(name = "read_files",
            description = "Read the content of files. Only input file paths present in the FILE_TREE. "
                    + "Never guess paths. If a file is missing, the result will say NOT FOUND.")
    public String readFiles(
            @ToolParam(description = "List of relative paths, e.g. ['src/App.tsx']")
            List<String> paths
    ) {
        log.info("LLM understood paths are "+paths);
        if (paths == null || paths.isEmpty()) {
            return "ERROR: no paths provided.";
        }

        StringBuilder out = new StringBuilder();

        for (String path : paths) {
            String cleanPath = path.startsWith("/") ? path.substring(1) : path;
            log.info("Requested file: {}", cleanPath);

            String content = null;
            try {
                var file = projectFileService.getFileContent(projectId, cleanPath);
                content = (file == null) ? null : file.content();
            } catch (Exception e) {
                log.warn("Could not read {}: {} and content is {}", cleanPath, e.getMessage(), content);
            }

            if (content == null) {
                out.append("--- FILE: ").append(cleanPath)
                        .append(" --- NOT FOUND. Do not request it again. ---\n");
            } else {
                out.append("--- START OF FILE: ").append(cleanPath).append(" ---\n")
                        .append(content)
                        .append("\n--- END OF FILE ---\n");
            }
        }
        return out.toString();
    }
}
