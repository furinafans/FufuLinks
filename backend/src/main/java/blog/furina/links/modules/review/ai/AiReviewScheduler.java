package blog.furina.links.modules.review.ai;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class AiReviewScheduler {
    private final AiReviewProperties properties;
    private final AiReviewService tasks;
    private final AiReviewClient client;
    private final AiModelSettingsService settings;
    private Semaphore capacity;
    private ThreadPoolExecutor workers;

    @PostConstruct
    void start() {
        int size = properties.concurrency();
        capacity = new Semaphore(size);
        workers = new ThreadPoolExecutor(size, size, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(size),
                Thread.ofPlatform().name("ai-review-", 0).factory());
    }

    @Scheduled(fixedDelay = 2000, initialDelay = 2000)
    void dispatch() {
        if (!settings.enabled()) {
            // 关闭功能后释放遗留任务，让申请回到人工队列。
            for (int count = 0; count < 8 && tasks.releaseDisabledTask(); count++) {
                // 每次只恢复一批，避免占用调度线程过久。
            }
            return;
        }
        for (int slot = 0; slot < properties.concurrency() && capacity.tryAcquire(); slot++) {
            try {
                workers.execute(this::runOne);
            } catch (RejectedExecutionException exception) {
                capacity.release();
                return;
            }
        }
    }

    private void runOne() {
        try {
            var work = tasks.claim();
            if (work == null) return;
            var report = client.review(work);
            try {
                tasks.finish(work, report);
            } catch (DuplicateKeyException exception) {
                // 同网址可能已被后台直接发布。原事务已回滚，保留申请交给人工核对。
                tasks.finish(work, report.suspected("网址已存在于友链库，需要人工复核"));
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException exception) {
            log.warn("AI 审核任务执行中断，将通过租约恢复（{}）", exception.getClass().getSimpleName());
        } finally {
            capacity.release();
        }
    }

    @PreDestroy
    void stop() {
        workers.shutdownNow();
    }
}
