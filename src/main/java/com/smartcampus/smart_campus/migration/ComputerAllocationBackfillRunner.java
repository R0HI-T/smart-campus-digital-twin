package com.smartcampus.smart_campus.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(3)
public class ComputerAllocationBackfillRunner implements ApplicationRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(ComputerAllocationBackfillRunner.class);

    private final ComputerAllocationBackfillService backfillService;

    public ComputerAllocationBackfillRunner(ComputerAllocationBackfillService backfillService) {
        this.backfillService = backfillService;
    }

    @Override
    public void run(ApplicationArguments args) {
        ComputerAllocationBackfillService.MigrationResult result = backfillService.backfill();
        logger.info(
                "Computer allocation migration verification complete: scanned={}, "
                        + "created={}, existing histories verified={}, alreadyApplied={}",
                result.computersScanned(),
                result.allocationsCreated(),
                result.existingAllocationsMatched(),
                result.alreadyApplied());
    }
}
