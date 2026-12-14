package com.smartcampus.smart_campus.entity;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface RoomRepository extends JpaRepository<RoomEntity, Long> {

    boolean existsByRoomNo(int roomNo);

    boolean existsByRoomNoAndIdNot(int roomNo, Long id);

    Optional<RoomEntity> findByRoomNo(int roomNo);

    List<RoomEntity> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select room from RoomEntity room where room.id = :roomId")
    Optional<RoomEntity> findByIdForUpdate(@Param("roomId") Long roomId);

    @Query("""
            select room
            from RoomEntity room
            join fetch room.floor floor
            join fetch floor.building
            where not exists (
                select booking.id
                from RoomBookingEntity booking
                where booking.room = room
                    and booking.status = :status
                    and booking.startAt < :endAt
                    and booking.endAt > :startAt
            )
            order by room.id asc
            """)
    List<RoomEntity> findAvailableRooms(
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("status") RoomBookingStatus status);
}
