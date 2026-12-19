package io.suraj.projects.lovable.entity;

import io.suraj.projects.lovable.entity.enums.MessageRole;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.mapstruct.EnumMapping;

import java.time.Instant;
import java.util.List;


@Entity
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumns({
            @JoinColumn(name = "project_id", referencedColumnName = "projectId",nullable = false),
            @JoinColumn(name = "user_id", referencedColumnName = "userId",nullable = false)
    })
    private ChatSession chatSession;

    @Enumerated(value=EnumType.STRING)
    @Column(nullable = false)
    private MessageRole role;

    @OneToMany(mappedBy = "chatMessage",cascade = CascadeType.ALL,fetch = FetchType.LAZY)
    @OrderBy("sequenceOrder ASC")
    private List<ChatEvent> chatEvent;

    @Column(columnDefinition = "text")
    private String content;

    private String toolsCalls;

    private Integer tokenUsed;

    @CreationTimestamp
    private Instant createdAt;
}
