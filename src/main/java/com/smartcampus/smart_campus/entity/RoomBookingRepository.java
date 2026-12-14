package com.smartcampus.smart_campus.entity;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomBookingRepository extends JpaRepository<RoomBookingEntity, Long> {

    List<RoomBookingEntity> findAllByRoom_IdOrderByStartAtAscIdAsc(Long roomId);

    List<RoomBookingEntity>
            findAllByRoom_IdAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAscIdAsc(
                    Long roomId,
                    Instant to,
                    Instant from);

    List<RoomBookingEntity> findAllByRoom_IdAndStatusOrderByStartAtAscIdAsc(
            Long roomId,
            RoomBookingStatus status);

    boolean existsByRoom_Id(Long roomId);

    boolean existsByRoom_IdAndStatusAndStartAtLessThanAndEndAtGreaterThan(
            Long roomId,
            RoomBookingStatus status,
            Instant requestedEndAt,
            Instant requestedStartAt);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<RoomBookingEntity>
            findFirstByRoom_IdAndStatusAndStartAtLessThanAndEndAtGreaterThanAndIdNotOrderByIdAsc(
                    Long roomId,
                    RoomBookingStatus status,
                    Instant requestedEndAt,
                    Instant requestedStartAt,
                    Long excludedBookingId);

    @Query("select booking.room.id from RoomBookingEntity booking where booking.id = :bookingId")
    Optional<Long> findRoomIdById(@Param("bookingId") Long bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from RoomBookingEntity booking where booking.id = :bookingId")
    Optional<RoomBookingEntity> findByIdForUpdate(@Param("bookingId") Long bookingId);
}
