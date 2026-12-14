package com.smartcampus.smart_campus.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(4)
public class LegacyComputerLabRelationshipMigrationRunner implements ApplicationRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(LegacyComputerLabRelationshipMigrationRunner.class);

    private final LegacyComputerLabRelationshipMigrationService migrationService;

    public LegacyComputerLabRelationshipMigrationRunner(
            LegacyComputerLabRelationshipMigrationService migrationService) {
        this.migrationService = migrationService;
    }

    @Override
    public void run(ApplicationArguments args) {
        LegacyComputerLabRelationshipMigrationService.MigrationResult result =
                migrationService.migrate();
        logger.info(
                "Stage 3.4B legacy computer lab migration: computers={}, equipment={}, "
                        + "allocations={}, columnDropped={}, alreadyApplied={}, "
                        + "foreignKeysDropped={}, indexesDropped={}, SQL={}",
                result.computersVerified(),
                result.equipmentPreserved(),
                result.allocationsPreserved(),
                result.columnDropped(),
                result.alreadyApplied(),
                result.foreignKeysDropped(),
                result.indexesDropped(),
                result.executedSql());
    }
}
