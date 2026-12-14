package com.smartcampus.smart_campus.exception;

public class EquipmentAllocationException extends RuntimeException {

    private final Code code;

    public EquipmentAllocationException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code getCode() {
        return code;
    }

    public enum Code {
        EQUIPMENT_NOT_FOUND,
        LAB_NOT_FOUND,
        CURRENT_ALLOCATION_NOT_FOUND,
        NO_ACTIVE_ALLOCATION,
        INVALID_LAB,
        ALLOCATION_CONFLICT,
        EQUIPMENT_NOT_OPERATIONAL,
        SAME_LAB,
        ALLOCATION_HISTORY_EXISTS,
        EQUIPMENT_LINKED_TO_COMPUTER
    }
}
