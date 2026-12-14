package com.smartcampus.smart_campus.exception;

public class RoomBookingException extends RuntimeException {

    private final Code code;

    public RoomBookingException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code getCode() {
        return code;
    }

    public enum Code {
        ROOM_NOT_FOUND,
        BOOKING_NOT_FOUND,
        INVALID_TIME_RANGE,
        BOOKING_CONFLICT
    }
}
