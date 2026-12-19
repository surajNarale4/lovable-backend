package io.suraj.projects.lovable.service.impl;

import io.suraj.projects.lovable.dto.subscription.PlanLimitsResponse;
import io.suraj.projects.lovable.dto.subscription.UsageTodayResponse;
import io.suraj.projects.lovable.entity.UsageLog;
import io.suraj.projects.lovable.repository.UsageLogRepository;
import io.suraj.projects.lovable.service.UsageService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class UsageServiceImpl implements UsageService {
    private UsageLogRepository usageLogRepository;

    UsageServiceImpl(UsageLogRepository usageLogRepository){
        this.usageLogRepository = usageLogRepository;
    }

    public void recordTokenUsage(String userId, Integer actualTokens) {
        LocalDate today = LocalDate.now();

        UsageLog todayLog = usageLogRepository.findByUserIdAndDate(userId, today).
                orElseGet(() -> createNewDailyLog(userId, today));

        todayLog.setTokensUsed(todayLog.getTokensUsed() + actualTokens);
        usageLogRepository.save(todayLog);
    }


    private UsageLog createNewDailyLog(String userId, LocalDate date) {
        UsageLog newLog = UsageLog.builder()
                .userId(userId)
                .date(date)
                .tokensUsed(0)
                .build();
        return usageLogRepository.save(newLog);
    }

    @Override
    public UsageTodayResponse getTodayUsageOfUser(Long userId) {
        return null;
    }

    @Override
    public PlanLimitsResponse getCurrentSubscriptionLimitsOfUser(Long userId) {
        return null;
    }
}
