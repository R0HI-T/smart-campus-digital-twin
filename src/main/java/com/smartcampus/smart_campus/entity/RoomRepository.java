package com.smartcampus.smart_campus.entity;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomRepository extends JpaRepository<RoomEntity, Long> {

    boolean existsByRoomNo(int roomNo);

    Optional<RoomEntity> findByRoomNo(int roomNo);

    List<RoomEntity> findAllByOrderByIdAsc();
}
