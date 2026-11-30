package com.aronagent.AsyncProgramming;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class MyCronSchedular {

    @Scheduled(cron = "*/5 * * * * *")
    void myCronSchedular() {
        log.info("Scheduler1 started... {}", Thread.currentThread().getName());
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

}
