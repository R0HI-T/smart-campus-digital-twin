package com.smartcampus.smart_campus.entity;

import java.util.List;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomBookingRepository extends JpaRepository<RoomBookingEntity, Long> {

    List<RoomBookingEntity> findAllByRoom_IdOrderByStartAtAscIdAsc(Long roomId);

    List<RoomBookingEntity> findAllByRoom_IdAndStatusOrderByStartAtAscIdAsc(
            Long roomId,
            RoomBookingStatus status);

    boolean existsByRoom_Id(Long roomId);

    boolean existsByRoom_IdAndStatusAndStartAtLessThanAndEndAtGreaterThan(
            Long roomId,
            RoomBookingStatus status,
            Instant requestedEndAt,
            Instant requestedStartAt);
}
