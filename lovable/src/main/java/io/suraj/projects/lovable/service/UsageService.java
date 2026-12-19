package io.suraj.projects.lovable.service;

import io.suraj.projects.lovable.dto.subscription.PlanLimitsResponse;
import io.suraj.projects.lovable.dto.subscription.UsageTodayResponse;
import org.springframework.ai.chat.metadata.Usage;

public interface UsageService {
    UsageTodayResponse getTodayUsageOfUser(Long userId);
    void recordTokenUsage(String userId, Integer actualToken);
    PlanLimitsResponse getCurrentSubscriptionLimitsOfUser(Long userId);
}
