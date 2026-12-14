package com.smartcampus.smart_campus.entity;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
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
}
