package com.smartcampus.smart_campus.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class ComputerEquipmentMigrationRunner implements ApplicationRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(ComputerEquipmentMigrationRunner.class);

    private final ComputerEquipmentMigrationService migrationService;

    public ComputerEquipmentMigrationRunner(ComputerEquipmentMigrationService migrationService) {
        this.migrationService = migrationService;
    }

    @Override
    public void run(ApplicationArguments args) {
        ComputerEquipmentMigrationService.MigrationResult result = migrationService.migrate();
        logger.info(
                "Computer equipment migration complete: scanned={}, created={}, linked={}, "
                        + "seeded unit fields set={}",
                result.computersScanned(),
                result.equipmentCreated(),
                result.associationsCreated(),
                result.seededUnitFieldsSet());
    }
}
