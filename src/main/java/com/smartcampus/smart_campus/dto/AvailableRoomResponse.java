package com.smartcampus.smart_campus.dto;

import com.smartcampus.smart_campus.entity.RoomType;

public record AvailableRoomResponse(
        Long roomId,
        int roomNo,
        RoomType roomType,
        int floorNo,
        String building) {
}
