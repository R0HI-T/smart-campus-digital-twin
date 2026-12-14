package com.smartcampus.smart_campus.migration;

import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerEntity;
import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerRepository;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import java.sql.Timestamp;
import java.sql.Date;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LegacyComputerLabRelationshipMigrationService {

    static final String MIGRATION_KEY = "stage-3.4b-retire-computer-lab";
    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("[A-Za-z0-9_$]+");

    private final JdbcTemplate jdbcTemplate;
    private final ComputerRepository computerRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentAllocationRepository allocationRepository;
    private final ApplicationMigrationMarkerRepository markerRepository;

    public LegacyComputerLabRelationshipMigrationService(
            JdbcTemplate jdbcTemplate,
            ComputerRepository computerRepository,
            EquipmentRepository equipmentRepository,
            EquipmentAllocationRepository allocationRepository,
            ApplicationMigrationMarkerRepository markerRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.computerRepository = computerRepository;
        this.equipmentRepository = equipmentRepository;
        this.allocationRepository = allocationRepository;
        this.markerRepository = markerRepository;
    }

    @Transactional
    public MigrationResult migrate() {
        boolean columnExists = columnExists();
        boolean alreadyApplied = markerRepository.existsById(MIGRATION_KEY);
        if (alreadyApplied && columnExists) {
            throw new IllegalStateException(
                    "Migration marker " + MIGRATION_KEY
                            + " exists but computer_entity.lab_id is still present.");
        }

        Snapshot before = snapshotAndValidate();
        List<String> foreignKeys = columnExists ? foreignKeyNames() : List.of();
        List<String> indexes = columnExists ? indexNames() : List.of();
        String migrationSql = columnExists
                ? buildDropSql(foreignKeys, indexes)
                : null;

        if (columnExists && !alreadyApplied) {
            jdbcTemplate.execute(migrationSql);
        }

        Snapshot after = snapshotAndValidate();
        if (!before.equals(after)) {
            throw new IllegalStateException(
                    "Computer or allocation data changed while retiring computer_entity.lab_id.");
        }

        if (!alreadyApplied) {
            markerRepository.saveAndFlush(
                    new ApplicationMigrationMarkerEntity(MIGRATION_KEY, Instant.now()));
        }

        return new MigrationResult(
                before.computers().size(),
                before.allocations().size(),
                before.equipment().size(),
                columnExists && !alreadyApplied,
                alreadyApplied,
                foreignKeys,
                indexes,
                migrationSql);
    }

    private Snapshot snapshotAndValidate() {
        List<ComputerSnapshot> computers = computerRepository.findAllForEquipmentMigration()
                .stream()
                .map(computer -> {
                    EquipmentEntity equipment = computer.getEquipment();
                    if (equipment == null || equipment.getId() == null) {
                        throw new IllegalStateException(
                                "Computer " + computer.getId()
                                        + " has no persisted equipment association.");
                    }
                    EquipmentEntity persistedEquipment = equipmentRepository
                            .findById(equipment.getId())
                            .orElseThrow(() -> new IllegalStateException(
                                    "Equipment " + equipment.getId() + " for computer "
                                            + computer.getId() + " does not exist."));
                    if (persistedEquipment.getCategory() != EquipmentCategory.COMPUTER) {
                        throw new IllegalStateException(
                                "Equipment " + persistedEquipment.getId()
                                        + " associated with computer " + computer.getId()
                                        + " is not category COMPUTER.");
                    }
                    return new ComputerSnapshot(
                            computer.getId(),
                            persistedEquipment.getId(),
                            persistedEquipment.getCategory().name());
                })
                .toList();

        Set<Long> equipmentIds = new HashSet<>();
        for (ComputerSnapshot computer : computers) {
            if (!equipmentIds.add(computer.equipmentId())) {
                throw new IllegalStateException(
                        "Equipment " + computer.equipmentId()
                                + " is associated with multiple computer profiles.");
            }
            if (allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                    computer.equipmentId()).isEmpty()) {
                throw new IllegalStateException(
                        "Computer " + computer.computerId()
                                + " has no allocation history; refusing to remove its legacy "
                                + "location column.");
            }
        }

        Long duplicateActiveEquipment = jdbcTemplate.query(
                "SELECT equipment_id FROM equipment_allocation "
                        + "WHERE allocation_status = 'ACTIVE' "
                        + "GROUP BY equipment_id HAVING COUNT(*) > 1 LIMIT 1",
                resultSet -> resultSet.next() ? resultSet.getLong(1) : null);
        if (duplicateActiveEquipment != null) {
            throw new IllegalStateException(
                    "Equipment " + duplicateActiveEquipment
                            + " has more than one active allocation.");
        }

        Integer invalidAllocationTargets = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM equipment_allocation allocation "
                        + "LEFT JOIN room_entity room ON room.id = allocation.lab_id "
                        + "WHERE room.id IS NULL OR room.room_type <> 'LAB'",
                Integer.class);
        if (invalidAllocationTargets != null && invalidAllocationTargets > 0) {
            throw new IllegalStateException(
                    "Found " + invalidAllocationTargets
                            + " allocation records whose target is not a valid lab.");
        }

        List<AllocationSnapshot> allocations = jdbcTemplate.query(
                "SELECT id, equipment_id, lab_id, allocation_status, allocated_at, "
                        + "closed_at, allocation_source FROM equipment_allocation ORDER BY id",
                (resultSet, rowNumber) -> new AllocationSnapshot(
                        resultSet.getLong("id"),
                        resultSet.getLong("equipment_id"),
                        resultSet.getLong("lab_id"),
                        resultSet.getString("allocation_status"),
                        instant(resultSet.getTimestamp("allocated_at")),
                        instant(resultSet.getTimestamp("closed_at")),
                        resultSet.getString("allocation_source")));
        List<EquipmentSnapshot> equipment = jdbcTemplate.query(
                "SELECT id, asset_tag, equipment_category, equipment_name, manufacturer, model, "
                        + "serial_number, purchase_date, purchase_cost, currency, equipment_status, "
                        + "created_at, updated_at FROM equipment_entity ORDER BY id",
                (resultSet, rowNumber) -> new EquipmentSnapshot(
                        resultSet.getLong("id"),
                        resultSet.getString("asset_tag"),
                        resultSet.getString("equipment_category"),
                        resultSet.getString("equipment_name"),
                        resultSet.getString("manufacturer"),
                        resultSet.getString("model"),
                        resultSet.getString("serial_number"),
                        dateString(resultSet.getDate("purchase_date")),
                        resultSet.getBigDecimal("purchase_cost"),
                        resultSet.getString("currency"),
                        resultSet.getString("equipment_status"),
                        instant(resultSet.getTimestamp("created_at")),
                        instant(resultSet.getTimestamp("updated_at"))));
        return new Snapshot(computers, equipment, allocations);
    }

    private boolean columnExists() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'computer_entity' AND column_name = 'lab_id'",
                Integer.class);
        return count != null && count > 0;
    }

    private List<String> foreignKeyNames() {
        List<ForeignKeyMetadata> foreignKeys = jdbcTemplate.query(
                "SELECT constraint_name, COUNT(*) AS column_count "
                        + "FROM information_schema.key_column_usage "
                        + "WHERE table_schema = DATABASE() AND table_name = 'computer_entity' "
                        + "AND constraint_name IN ("
                        + "SELECT constraint_name FROM information_schema.key_column_usage "
                        + "WHERE table_schema = DATABASE() AND table_name = 'computer_entity' "
                        + "AND column_name = 'lab_id' AND referenced_table_name IS NOT NULL) "
                        + "GROUP BY constraint_name ORDER BY constraint_name",
                (resultSet, rowNumber) -> new ForeignKeyMetadata(
                        resultSet.getString("constraint_name"),
                        resultSet.getInt("column_count")));
        for (ForeignKeyMetadata foreignKey : foreignKeys) {
            if (foreignKey.columnCount() != 1) {
                throw new IllegalStateException(
                        "Foreign key " + foreignKey.name()
                                + " spans multiple columns; refusing to remove it.");
            }
        }
        return foreignKeys.stream().map(ForeignKeyMetadata::name).toList();
    }

    private List<String> indexNames() {
        List<IndexMetadata> indexes = jdbcTemplate.query(
                "SELECT index_name, COUNT(*) AS column_count, "
                        + "SUM(column_name = 'lab_id') AS legacy_column_count "
                        + "FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'computer_entity' "
                        + "AND index_name <> 'PRIMARY' "
                        + "GROUP BY index_name ORDER BY index_name",
                (resultSet, rowNumber) -> new IndexMetadata(
                        resultSet.getString("index_name"),
                        resultSet.getInt("column_count"),
                        resultSet.getInt("legacy_column_count")));
        for (IndexMetadata index : indexes) {
            if (index.legacyColumnCount() == 0) {
                continue;
            }
            if (index.columnCount() != 1 || index.legacyColumnCount() != 1) {
                throw new IllegalStateException(
                        "Index " + index.name()
                                + " includes lab_id and other columns; refusing to drop it.");
            }
        }
        return indexes.stream()
                .filter(index -> index.legacyColumnCount() == 1)
                .map(IndexMetadata::name)
                .toList();
    }

    private String buildDropSql(List<String> foreignKeys, List<String> indexes) {
        List<String> clauses = new ArrayList<>();
        for (String foreignKey : foreignKeys) {
            clauses.add("DROP FOREIGN KEY " + quoteIdentifier(foreignKey));
        }
        for (String index : indexes) {
            clauses.add("DROP INDEX " + quoteIdentifier(index));
        }
        clauses.add("DROP COLUMN `lab_id`");
        return "ALTER TABLE `computer_entity` " + String.join(", ", clauses);
    }

    private String quoteIdentifier(String identifier) {
        if (identifier == null || !SAFE_IDENTIFIER.matcher(identifier).matches()) {
            throw new IllegalStateException(
                    "Unexpected database identifier discovered for legacy lab mapping.");
        }
        return "`" + identifier + "`";
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static String dateString(Date date) {
        return date == null ? null : date.toLocalDate().toString();
    }

    public record MigrationResult(
            int computersVerified,
            int allocationsPreserved,
            long equipmentPreserved,
            boolean columnDropped,
            boolean alreadyApplied,
            List<String> foreignKeysDropped,
            List<String> indexesDropped,
            String executedSql) {
    }

    private record ComputerSnapshot(Long computerId, Long equipmentId, String category) {
    }

    private record EquipmentSnapshot(
            Long id,
            String assetTag,
            String category,
            String name,
            String manufacturer,
            String model,
            String serialNumber,
            String purchaseDate,
            BigDecimal purchaseCost,
            String currency,
            String status,
            Instant createdAt,
            Instant updatedAt) {
    }

    private record AllocationSnapshot(
            Long id,
            Long equipmentId,
            Long labId,
            String status,
            Instant allocatedAt,
            Instant closedAt,
            String source) {
    }

    private record IndexMetadata(String name, int columnCount, int legacyColumnCount) {
    }

    private record ForeignKeyMetadata(String name, int columnCount) {
    }

    private record Snapshot(
            List<ComputerSnapshot> computers,
            List<EquipmentSnapshot> equipment,
            List<AllocationSnapshot> allocations) {
    }
}
